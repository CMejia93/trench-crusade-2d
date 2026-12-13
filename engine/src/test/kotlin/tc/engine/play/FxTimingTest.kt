package tc.engine.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** APP-18: a board that appears mid-animation resumes it; a finished animation is never replayed. */
class FxTimingTest {
    @Test fun startsAtZero() = assertEquals(0f, FxTiming.resume(1000, 0))
    @Test fun resumesHalfWay() = assertEquals(0.5f, FxTiming.resume(1000, 500))
    @Test fun aClockBehindTheStartCountsAsZero() = assertEquals(0f, FxTiming.resume(1000, -20))
    @Test fun endedAnimationIsNotReplayed() { assertNull(FxTiming.resume(1000, 1000)); assertNull(FxTiming.resume(1000, 5000)) }
    @Test fun emptyAnimationIsNeverShown() = assertNull(FxTiming.resume(0, 0))
}
