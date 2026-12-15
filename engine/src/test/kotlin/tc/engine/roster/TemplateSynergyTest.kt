package tc.engine.roster

import org.junit.jupiter.api.Tag

// BUILD-16: half 0 of the Court template synergy check, see TemplateSynergyBase.
@Tag("slow")
class TemplateSynergyTest : TemplateSynergyBase(0)
