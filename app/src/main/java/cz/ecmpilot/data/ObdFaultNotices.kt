package cz.ecmpilot.data

import cz.ecmpilot.model.ElmStatus

/** One notice per repository/process lifetime, shared by phone and Android Auto.
 * Reconnects, transport changes and repeated gateway retries do not reset it.
 * This is transient UI state: it never becomes a vehicle command or a saved receipt.
 */
internal class ObdFaultNotices {
    private var notified = false

    @Synchronized fun observe(status: ElmStatus): String? {
        val fault = status.fault ?: return null
        if (notified || status.adapter == null) return null
        notified = true
        return fault.message
    }
}
