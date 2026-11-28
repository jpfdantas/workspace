-- Continuous Token Bucket rate limiter (ADR-014)
-- KEYS[1]: tokens key
-- KEYS[2]: timestamp key
-- ARGV[1]: replenish rate (tokens per second)
-- ARGV[2]: burst capacity (max tokens)
-- ARGV[3]: current epoch seconds (float/number)
-- ARGV[4]: requested tokens (usually 1)
-- Returns: { allowed (1 or 0), remaining_tokens, retry_after_seconds }

local tokens_key = KEYS[1]
local timestamp_key = KEYS[2]

local rate = tonumber(ARGV[1])
local capacity = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local requested = tonumber(ARGV[4])

local fill_time = capacity / rate
local ttl = math.max(1, math.floor(fill_time * 2))

local last_tokens = tonumber(redis.call("get", tokens_key))
if last_tokens == nil then
    last_tokens = capacity
end

local last_refreshed = tonumber(redis.call("get", timestamp_key))
if last_refreshed == nil then
    last_refreshed = 0
end

local delta = math.max(0, now - last_refreshed)
local filled_tokens = math.min(capacity, last_tokens + (delta * rate))
local allowed = filled_tokens >= requested
local new_tokens = filled_tokens
local allowed_num = 0
local retry_after = 0

if allowed then
    new_tokens = filled_tokens - requested
    allowed_num = 1
else
    local deficit = requested - filled_tokens
    retry_after = math.max(1, math.ceil(deficit / rate))
end

redis.call("setex", tokens_key, ttl, tostring(new_tokens))
redis.call("setex", timestamp_key, ttl, tostring(now))

return { allowed_num, math.floor(new_tokens), retry_after }
