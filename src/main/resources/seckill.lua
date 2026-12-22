local now = tonumber(redis.call('TIME')[1])
local window = redis.call('hmget', KEYS[4], 'begin', 'end')
if not window[1] or now < tonumber(window[1]) or now >= tonumber(window[2]) then
    return 3
end

if redis.call('sismember', KEYS[2], ARGV[2]) == 1 then
    return 2
end
if (tonumber(redis.call('get', KEYS[1])) or 0) <= 0 then
    return 1
end

redis.call('xadd', KEYS[3], '*', 'voucherId', ARGV[1], 'userId', ARGV[2], 'id', ARGV[3])
redis.call('decr', KEYS[1])
redis.call('sadd', KEYS[2], ARGV[2])
return 0
