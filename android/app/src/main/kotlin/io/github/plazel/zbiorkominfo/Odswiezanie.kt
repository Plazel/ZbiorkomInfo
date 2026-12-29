package io.github.plazel.zbiorkominfo

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.github.plazel.zbiorkominfo.core.Baza
import io.github.plazel.zbiorkominfo.core.areaOfCity
import java.util.concurrent.TimeUnit

/** Raz na 12 godzin, w tle i bez roamingu: nowsze rozkłady wybranego miasta – żeby były w telefonie także bez internetu. */
class Odswiezanie(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result { val s = applicationContext.stan; val k = s.kod ?: return Result.success(); return if (runCatching { s.baza.sync(areaOfCity(k)) }.getOrDefault(Baza.Wynik.BRAK_SIECI) == Baza.Wynik.BRAK_SIECI) Result.retry() else Result.success() }
    companion object { fun zaplanuj(c: Context) = runCatching { WorkManager.getInstance(c).enqueueUniquePeriodicWork("rozklady", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequest.Builder(Odswiezanie::class.java, 12, TimeUnit.HOURS).setInitialDelay(6, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_ROAMING).setRequiresBatteryNotLow(true).build()).build()) } }
}
