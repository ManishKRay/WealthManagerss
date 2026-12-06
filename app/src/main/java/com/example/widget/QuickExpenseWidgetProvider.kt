package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.domain.FinanceCalculators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Privacy-safe Home Screen Widget displaying Today's Spend and Monthly Spend / Budget Left
 * (without exposing sensitive bank or net worth balances), with a 1-tap button directly into
 * Quick Open Expenses without unlocking.
 */
class QuickExpenseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsNow(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(context, QuickExpenseWidgetProvider::class.java)
                    )
                    if (ids.isNotEmpty()) {
                        updateWidgetsNow(context, manager, ids)
                    }
                }
            }
        }

        private suspend fun updateWidgetsNow(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val prefs = AppPreferencesRepository(context).readSnapshotSync()
            FinanceCalculators.setCurrency(prefs.currencyCode)
            val db = AppDatabase.getInstance(context)
            val txs = db.transactionDao().getAllOnce()
            val budgets = db.budgetDao().getAllOnce()

            val now = Calendar.getInstance()
            val todayStart = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val monthStart = (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val todaySpend = txs.filter { it.type == "EXPENSE" && it.dateMillis >= todayStart }.sumOf { it.amount }
            val monthSpend = txs.filter { it.type == "EXPENSE" && it.dateMillis >= monthStart }.sumOf { it.amount }
            val overallBudget = budgets.find { it.category == "ALL" || it.category == "Overall Monthly" }?.monthlyLimit
                ?: budgets.sumOf { it.monthlyLimit }

            val todayFormatted = FinanceCalculators.formatCompactInr(todaySpend)
            val (secondLabel, secondVal) = if (overallBudget > 0.0) {
                val left = overallBudget - monthSpend
                if (left >= 0.0) "BUDGET LEFT" to FinanceCalculators.formatCompactInr(left)
                else "OVER BUDGET" to FinanceCalculators.formatCompactInr(-left)
            } else {
                "THIS MONTH" to FinanceCalculators.formatCompactInr(monthSpend)
            }

            val quickExpenseIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_EXPENSES
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val quickPending = PendingIntent.getActivity(
                context,
                9101,
                quickExpenseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (id in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_quick_expense).apply {
                    setTextViewText(R.id.widget_today_spend, todayFormatted)
                    setTextViewText(R.id.widget_budget_label, secondLabel)
                    setTextViewText(R.id.widget_month_spend, secondVal)
                    setOnClickPendingIntent(R.id.widget_quick_add_btn, quickPending)
                    setOnClickPendingIntent(R.id.widget_root, quickPending)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
