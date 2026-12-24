package dev.bballmaps.api

import com.github.benmanes.caffeine.cache.Caffeine
import dev.bballmaps.Config
import dev.bballmaps.auth.UserError
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/** At most [max] calls per key in each [window]. Counts are in memory, so they are per server instance. */
class RateLimiter(private val max: Int, window: Duration) {
    private val counts = Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(window).build<String, AtomicInteger>()

    fun check(key: String) {
        if (counts.get(key) { AtomicInteger() }.incrementAndGet() > max) {
            throw UserError("Too many requests. Try again later.")
        }
    }
}

object Limits {
    private val hour = Duration.ofHours(1)

    /** Per caller address: stops one machine from emailing many people, or guessing codes for many emails. */
    val requestCode = RateLimiter(20, hour)
    val verifyCode = RateLimiter(60, hour)

    /** Per user. */
    val ask = RateLimiter(Config.askPerHour, hour)
}

/**
 * The caller's address. Each proxy appends the address it saw to X-Forwarded-For, so with [trustedProxies]
 * in front, the entry that many from the end is real; anything before it was sent by the caller.
 */
fun clientAddress(remote: String, forwardedFor: List<String>, trustedProxies: Int): String {
    val hops = forwardedFor.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
    if (trustedProxies <= 0 || hops.isEmpty()) return remote
    return hops[(hops.size - trustedProxies).coerceAtLeast(0)]
}
