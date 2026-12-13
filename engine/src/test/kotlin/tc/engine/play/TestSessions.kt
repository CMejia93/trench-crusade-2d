package tc.engine.play

/**
 * TEST-2: a session for tests never holds the game thread after an Activation ends. [InteractiveSession.endPauseMs] (1 s by
 * default, APP-3) is not turned off by `pace = 0`, so a whole game of 40-80 Activations spent most of its time waiting.
 * Every session test uses this, except `ActivationEndSessionTest`, which tests the pause itself.
 */
fun InteractiveSession.noPause(): InteractiveSession = apply { endPauseMs = 0 }
