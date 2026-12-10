package io.github.sparkcyf.voicesipagent.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager

/** Maps active mobile subscriptions to the 1-based slots shown on the phone. */
object Sims {
    private data class Sim(val slot: Int, val subId: Int)

    @SuppressLint("MissingPermission")
    private fun list(ctx: Context): List<Sim> {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val manager = ctx.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return runCatching { manager.activeSubscriptionInfoList.orEmpty() }.getOrDefault(emptyList()).map {
            Sim(it.simSlotIndex + 1, it.subscriptionId)
        }.sortedBy { it.slot }
    }

    fun subIdForSlot(ctx: Context, slot: Int): Int? = list(ctx).firstOrNull { it.slot == slot }?.subId

    fun slotForSubId(ctx: Context, subId: Int): Int? = list(ctx).firstOrNull { it.subId == subId }?.slot

    fun dual(ctx: Context): Boolean = list(ctx).size > 1
}
