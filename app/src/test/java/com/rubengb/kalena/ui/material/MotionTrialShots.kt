package com.rubengb.kalena.ui.material

import org.junit.After
import org.junit.Before

/** The same audits with Material 3 Expressive's springs (MotionTrial), to film old and new side by side (16-dic). */
class MotionTrialShots : AppAuditShots() {
    @Before fun springs() { com.rubengb.kalena.ui.theme.MotionTrial.expressive = true }
    @After fun back() { com.rubengb.kalena.ui.theme.MotionTrial.expressive = false }
}
