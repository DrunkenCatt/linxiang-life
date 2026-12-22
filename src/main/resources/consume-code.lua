if redis.call('pttl', KEYS[1]) <= 0 or redis.call('get', KEYS[1]) ~= ARGV[1] then
    return 0
end
return redis.call('del', KEYS[1])
