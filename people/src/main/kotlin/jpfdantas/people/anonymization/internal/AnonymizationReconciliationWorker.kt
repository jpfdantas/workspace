package jpfdantas.people.anonymization.internal

import io.micrometer.core.instrument.MeterRegistry
import jpfdantas.people.anonymization.PersonAnonymizedEvent
import jpfdantas.people.client.ContactPointsClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.PageRequest
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Periodically reconciles `PENDING_PROPAGATION` anonymization requests once `contact-points` recovers (ADR-006).
 */
@Component
class AnonymizationReconciliationWorker(
    private val anonymizationRepository: AnonymizationRequestRepository,
    private val contactPointsClient: ContactPointsClient,
    private val eventPublisher: ApplicationEventPublisher,
    private val meterRegistry: MeterRegistry,
    @Value("\${integration.anonymization.reconciliation.enabled:true}")
    private val enabled: Boolean = true,
    @Value("\${integration.anonymization.reconciliation.batch-size:50}")
    private val batchSize: Int = DEFAULT_BATCH_SIZE,
) {
    private val logger = LoggerFactory.getLogger(AnonymizationReconciliationWorker::class.java)

    @Scheduled(fixedDelayString = "\${integration.anonymization.reconciliation.fixed-delay-ms:30000}")
    fun reconcileScheduled() {
        if (!enabled) {
            return
        }
        reconcilePendingPropagations()
    }

    @Transactional
    fun reconcilePendingPropagations(): Int {
        val pending =
            anonymizationRepository.findAllByStatusOrderByRequestedAtAsc(
                status = AnonymizationRequestEntity.STATUS_PENDING_PROPAGATION,
                pageable = PageRequest.of(0, batchSize),
            )
        if (pending.isEmpty()) {
            return 0
        }

        var reconciledCount = 0
        val groupedByPerson = pending.groupBy { it.personId }
        for ((personId, requests) in groupedByPerson) {
            if (contactPointsClient.propagateAnonymizationAsServiceAccount(personId)) {
                markCompleted(requests)
                reconciledCount += requests.size
                meterRegistry.counter(METRIC_SUCCEEDED).increment(requests.size.toDouble())
                logger.info(
                    "Reconciled pending anonymization propagation: personId={}, requestsCompleted={}",
                    personId,
                    requests.size,
                )
            } else {
                meterRegistry.counter(METRIC_FAILED).increment(requests.size.toDouble())
                logger.debug("Deferred anonymization reconciliation (downstream unavailable): personId={}", personId)
            }
        }
        return reconciledCount
    }

    private fun markCompleted(requests: List<AnonymizationRequestEntity>) {
        val now = Instant.now()
        requests.forEach { request ->
            request.status = AnonymizationRequestEntity.STATUS_COMPLETED
            request.contactPointsPropagated = true
            request.completedAt = now
            anonymizationRepository.save(request)
            eventPublisher.publishEvent(
                PersonAnonymizedEvent(
                    requestId = request.id,
                    personId = request.personId,
                    subjectHash = request.subjectHash,
                    actorId = RECONCILIATION_ACTOR_ID,
                    contactPointsPropagated = true,
                    occurredAt = now,
                ),
            )
        }
    }

    companion object {
        const val RECONCILIATION_ACTOR_ID = "anonymization-reconciliation-worker"
        private const val DEFAULT_BATCH_SIZE = 50
        private const val METRIC_SUCCEEDED = "anonymization_reconciliation_succeeded_total"
        private const val METRIC_FAILED = "anonymization_reconciliation_failed_total"
    }
}
