package app.homemeters.android

import app.homemeters.shared.calc.asMeter
import app.homemeters.shared.calc.withTariff
import app.homemeters.shared.calc.withoutTariff
import app.homemeters.shared.calc.withoutAbschlag
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.homemeters.android.ui.HeatingType
import app.homemeters.android.ui.ThemeMode
import app.homemeters.android.ui.fmt
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.meterCalc
import app.homemeters.shared.model.OilEntry
import app.homemeters.shared.model.Payment
import app.homemeters.shared.model.Reading
import app.homemeters.shared.model.Delivery
import app.homemeters.shared.model.derivedModules
import app.homemeters.shared.model.Heating
import app.homemeters.shared.model.HeatingSource
import app.homemeters.shared.model.StockCheck
import app.homemeters.shared.model.UnitStatement
import app.homemeters.android.ui.defaultHeatingSource
import app.homemeters.shared.repo.StateRepository
import app.homemeters.shared.repo.StateRepository.CommitResult
import app.homemeters.shared.repo.StateRepository.LoadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** App state holder: wires the shared repository to Compose UI state. */
class AppModel(
    val repo: StateRepository,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
) {
    /** True while the app is used without an account: data stays on this phone (see [enterLocal]). */
    var localMode by mutableStateOf(repo.isLocalMode())
        private set
    var loggedIn by mutableStateOf(repo.isLoggedIn() || repo.isLocalMode())
        private set
    var section by mutableStateOf(app.homemeters.android.ui.Section.SUM)
    var status by mutableStateOf(Status())
    var loading by mutableStateOf(true)
        private set
    var dataVersion by mutableIntStateOf(0)
        private set

    /** Appearance choice, persisted on the device. */
    var themeMode by mutableStateOf(ThemeMode.byId(prefs.getString(PREF_THEME, null)))
        private set

    /**
     * Heating types chosen on this device (docs/heating-plan.md, phase 2). Null = not chosen yet,
     * which shows onboarding. Kept on the device, not in the account data, so it survives the
     * v2 format that is still written. The demo keeps its own copy in memory.
     */
    var heatingTypes by mutableStateOf<List<HeatingType>?>(readHeatingChoice())
        private set

    /** Settings replace the section screens while open (bottom bar hidden). */
    var showSettings by mutableStateOf(false)
        private set

    fun selectTheme(mode: ThemeMode) {
        themeMode = mode
        prefs.edit { putString(PREF_THEME, mode.id) }
    }

    /** True while the in-memory demo account is open (see [enterDemo]). */
    var demo by mutableStateOf(false)
        private set

    /** Opens the demo account with sample data. Nothing is sent to or saved on the server. */
    fun enterDemo() {
        demo = true
        repo.loadLocal(DemoData.state())
        heatingTypes = listOf(HeatingType.OIL)
        loggedIn = true
        loading = false
        section = app.homemeters.android.ui.Section.SUM
        setStatus("Демо-аккаунт: изменения действуют только до выхода из демо.", "")
    }

    /** Starts without an account. Records are kept on this phone and move to the account on sign-up or login. */
    fun enterLocal() {
        repo.enterLocalMode()
        localMode = true
        loggedIn = true
        loading = false
        section = app.homemeters.android.ui.Section.SUM
        setStatus(LOCAL_MSG, "")
        dataVersion++
    }

    private fun exitDemo() {
        demo = false
        repo.clearLocal()
        heatingTypes = readHeatingChoice()
        loggedIn = false
        showSettings = false
        section = app.homemeters.android.ui.Section.SUM
        clearStatus()
    }

    /**
     * The data the house was last drawn for. Session-only: the house rises on the first
     * visit of an app session and again whenever the figures change (see SummaryScreen).
     */
    var houseKey: Any? = null

    /** Saves the heating choice. In the demo it only changes the copy in memory. */
    fun chooseHeating(types: List<HeatingType>) {
        heatingTypes = types
        if (!demo) prefs.edit { putString(PREF_HEATING, types.joinToString(",") { it.id }) }
    }

    private fun forgetHeatingChoice() {
        heatingTypes = null
        prefs.edit { remove(PREF_HEATING) }
    }

    private fun readHeatingChoice(): List<HeatingType>? =
        prefs.getString(PREF_HEATING, null)?.split(',')?.mapNotNull { HeatingType.byId(it) }

    /** Which chosen heating source the Отопление tab shows (session only). */
    var heatingFocus by mutableStateOf<HeatingType?>(null)

    /** Module/housing setup applies only once the v3 format is on (never in the demo, which has its own data). */
    val setupEnabled: Boolean get() = !demo && repo.heatingV3Enabled

    /** Modules in use: the chosen ones, else what existing data implies, else all of them. */
    private fun effectiveModules(): List<String> =
        stateNow.modules ?: stateNow.derivedModules() ?: app.homemeters.shared.model.MODULE_IDS

    /** First run: v3 is on and nothing says which modules this account uses. */
    val needsSetup: Boolean get() = setupEnabled && stateNow.modules == null && stateNow.derivedModules() == null

    /** True while «Что отслеживать» is open from Настройки. */
    var showSetup by mutableStateOf(false)
        private set

    fun openSetup() { showSetup = true }
    fun closeSetup() { showSetup = false }

    fun moduleOn(id: String): Boolean = !setupEnabled || id in effectiveModules()

    /** «Дом» (the cost summary) is for people who track housing expenses; hidden only after «Нет, только счётчики». */
    val homeOn: Boolean get() = !setupEnabled || stateNow.profile.housing != "none"

    private fun sectionOn(s: app.homemeters.android.ui.Section): Boolean = when (s) {
        app.homemeters.android.ui.Section.SUM -> homeOn
        app.homemeters.android.ui.Section.POWER -> moduleOn("power")
        app.homemeters.android.ui.Section.WATER -> moduleOn("water")
        app.homemeters.android.ui.Section.OIL -> moduleOn("heating")
        app.homemeters.android.ui.Section.RENT -> moduleOn("rent")
        app.homemeters.android.ui.Section.NK -> moduleOn("nk")
    }

    /** The section to show: the chosen one, or the first that exists when it was switched off. */
    val effectiveSection: app.homemeters.android.ui.Section
        get() = if (sectionOn(section)) section
        else app.homemeters.android.ui.Section.entries.firstOrNull { sectionOn(it) } ?: app.homemeters.android.ui.Section.SUM

    /** Answers the setup screen starts from. */
    data class SetupStart(val exp: String, val housing: String, val modules: Set<String>)

    fun setupStart(): SetupStart {
        val h = stateNow.profile.housing
        val exp = if (h == "none") "no" else if (h.isNotEmpty()) "yes" else ""
        val mods = if (needsSetup) app.homemeters.shared.model.MODULE_IDS.toSet() else effectiveModules().toSet()
        return SetupStart(exp, if (exp == "yes") h else "", mods)
    }

    fun saveSetup(housing: String, modules: List<String>) {
        val first = needsSetup
        showSetup = false
        showSettings = false
        section = app.homemeters.android.ui.Section.SUM
        commit(if (first) "Готово. Всё настроено." else "Настройки сохранены.") {
            it.copy(modules = modules, profile = it.profile.copy(housing = housing))
        }
    }

    /** New sources are written only in the demo, or once the v3 format is switched on. */
    val canSaveHeating: Boolean get() = demo || repo.heatingV3Enabled

    fun heatingSource(type: HeatingType): HeatingSource? =
        stateNow.heating.sources.firstOrNull { it.id == type.id }

    private fun updateHeating(type: HeatingType, message: String, mutate: (HeatingSource) -> HeatingSource): String? {
        if (!canSaveHeating) return NOT_SAVED_MSG
        commit(message) { s ->
            val current = s.heating.sources.firstOrNull { it.id == type.id } ?: defaultHeatingSource(type)
            s.copy(heating = Heating(s.heating.sources.filter { it.id != type.id } + mutate(current)))
        }
        return null
    }

    /** Meter readings (and the heat-meter readings of a heat pump when [heat] is true). */
    fun addHeatingReading(type: HeatingType, date: String, value: Double, heat: Boolean = false): String? {
        if (date.isBlank()) return "Укажите дату."
        val src = heatingSource(type) ?: defaultHeatingSource(type)
        val list = if (heat) src.heat else src.readings
        val after = list.filter { it.date > date }.minByOrNull { it.date }
        if (after != null && value > after.value) {
            return "Больше более позднего показания (${fmt(after.value, 1)}). Проверьте дату или число."
        }
        return updateHeating(type, "Показание добавлено.") { cur ->
            if (heat) {
                cur.copy(heat = (cur.heat.filter { it.date != date } + Reading(date, value)).sortedBy { it.date })
            } else {
                cur.copy(readings = (cur.readings.filter { it.date != date } + Reading(date, value)).sortedBy { it.date })
            }
        }
    }

    fun saveHeatingSettings(
        type: HeatingType,
        price: Double,
        base: Double,
        abs: Double,
        norm: Double,
        kwhPerUnit: Double,
        capacity: Double,
        since: String,
        fix: Boolean,
    ): String? {
        badDate(since)?.let { return it }
        return updateHeating(type, "Тариф сохранён.") { cur ->
            val m = cur.asMeter().withTariff(price, base, abs, since, fix)
            cur.copy(
                price = m.price, base = m.base, abs = m.abs, tariffs = m.tariffs, abschlags = m.abschlags,
                norm = norm, kwhPerUnit = kwhPerUnit, capacity = capacity,
            )
        }
    }

    /** Removes one entry of the price history ([abschlag] = false) or of the Abschlag history. */
    fun deleteHeatingHistory(type: HeatingType, date: String, abschlag: Boolean) {
        updateHeating(type, "Запись истории удалена.") { cur ->
            val m = if (abschlag) cur.asMeter().withoutAbschlag(date) else cur.asMeter().withoutTariff(date)
            cur.copy(price = m.price, base = m.base, abs = m.abs, tariffs = m.tariffs, abschlags = m.abschlags)
        }
    }

    fun addHeatingDelivery(type: HeatingType, date: String, kg: Double, eur: Double): String? {
        if (date.isBlank()) return "Укажите дату."
        return updateHeating(type, "Поставка записана.") { cur ->
            cur.copy(deliveries = (cur.deliveries + Delivery(date, kg, eur)).sortedBy { it.d })
        }
    }

    fun addHeatingStockCheck(type: HeatingType, date: String, kg: Double): String? {
        if (date.isBlank()) return "Укажите дату."
        return updateHeating(type, "Замер склада записан.") { cur ->
            cur.copy(checks = (cur.checks.filter { it.d != date } + StockCheck(date, kg)).sortedBy { it.d })
        }
    }

    fun addHeatingStatement(type: HeatingType, date: String, units: Double, eur: Double): String? {
        if (date.isBlank()) return "Укажите дату."
        return updateHeating(type, "Выписка сохранена.") { cur ->
            cur.copy(statements = (cur.statements + UnitStatement(d = date, units = units, eur = eur)).sortedBy { it.d })
        }
    }

    fun openSettings() {
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
    }

    data class Status(val text: String = "", val kind: String = "", val actionLabel: String? = null)

    private var statusAction: (suspend () -> Unit)? = null
    private var spikeConfirmPending = false

    init {
        // Every state change (optimistic or after the server answers) re-renders the screens.
        repo.onChange = { dataVersion++ }
        refresh()
    }

    /**
     * Current data for the screens. Reading [dataVersion] here makes Compose
     * re-read the state whenever the repository changes it.
     */
    val stateNow: app.homemeters.shared.model.HomeState
        get() {
            @Suppress("UNUSED_EXPRESSION") dataVersion
            return repo.state
        }

    fun refresh() {
        if (demo) return
        if (!repo.isLoggedIn() && !repo.isLocalMode()) {
            loggedIn = false
            localMode = false
            loading = false
            return
        }
        scope.launch {
            loading = true
            when (val r = repo.load()) {
                is LoadResult.Unauthorized -> {
                    loggedIn = false
                    setStatus("Сессия истекла. Войдите снова.", "err")
                }
                is LoadResult.Error -> setStatus(r.message, "err")
                is LoadResult.Offline -> setStatus(r.message, "err")
                is LoadResult.Empty -> setStatus(r.message, "")
                is LoadResult.Fresh -> when {
                    r.adopted -> setStatus("Данные, внесённые без аккаунта, перенесены в аккаунт.", "ok")
                    localMode -> setStatus(LOCAL_MSG, "")
                    else -> clearStatus()
                }
            }
            // Existing oil users are not asked: an account with oil data already heats with oil.
            if (!demo && heatingTypes == null && repo.state.oil.entries.isNotEmpty()) {
                chooseHeating(listOf(HeatingType.OIL))
            }
            loading = false
            dataVersion++
        }
    }

    fun login(login: String, password: String, onDone: (String?) -> Unit) {
        scope.launch {
            when (val r = repo.login(login, password)) {
                is app.homemeters.shared.net.AuthResult.Ok -> {
                    localMode = false
                    loggedIn = true
                    onDone(null)
                    refresh()
                }
                is app.homemeters.shared.net.AuthResult.Failure -> onDone(loginError(r.status))
            }
        }
    }

    fun register(login: String, password: String, onDone: (String?) -> Unit) {
        scope.launch {
            when (val r = repo.register(login, password)) {
                is app.homemeters.shared.net.AuthResult.Ok -> {
                    localMode = false
                    loggedIn = true
                    onDone(null)
                    refresh()
                }
                is app.homemeters.shared.net.AuthResult.Failure -> onDone(registerError(r.status))
            }
        }
    }

    fun logout() {
        scope.launch {
            if (demo) {
                exitDemo()
                return@launch
            }
            if (localMode) {
                // «Создать аккаунт или войти»: the records stay on the phone until an account takes them
                repo.leaveLocalMode()
                localMode = false
                loggedIn = false
                showSettings = false
                section = app.homemeters.android.ui.Section.SUM
                clearStatus()
                return@launch
            }
            repo.logout()
            loggedIn = false
            forgetHeatingChoice()
            showSettings = false
            section = app.homemeters.android.ui.Section.SUM
            clearStatus()
        }
    }

    fun selectSection(s: app.homemeters.android.ui.Section) {
        section = s
        spikeConfirmPending = false
    }

    fun setStatus(text: String, kind: String = "", actionLabel: String? = null, action: (suspend () -> Unit)? = null) {
        status = Status(text, kind, actionLabel)
        statusAction = action
    }

    fun clearStatus() {
        status = Status()
        statusAction = null
    }

    fun runStatusAction() {
        val a = statusAction ?: return
        scope.launch { a() }
    }

    /**
     * Optimistic commit wrapper used by every mutation.
     * Trailing lambda = [mutate]; [onSaved] lets one caller (markPaid) install its undo action.
     */
    private fun commit(
        message: String,
        onSaved: (suspend () -> Unit)? = null,
        mutate: (app.homemeters.shared.model.HomeState) -> app.homemeters.shared.model.HomeState,
    ) {
        scope.launch {
            if (demo) {
                repo.applyLocal(mutate)
                if (onSaved != null) onSaved() else setStatus(message, "ok")
                return@launch
            }
            when (val r = repo.commit(message, mutate)) {
                is CommitResult.Saved -> {
                    if (onSaved != null) onSaved() else setStatus(r.message, "ok")
                }
                is CommitResult.ConflictReloaded -> setStatus(r.message, "err")
                is CommitResult.OfflineSaved -> setStatus(
                    r.message,
                    "wait",
                    "Отправить сейчас",
                ) { retryPendingPush() }
                is CommitResult.Unauthorized -> {
                    loggedIn = false
                    setStatus("Сессия истекла. Войдите снова.", "err")
                }
                is CommitResult.Error -> setStatus(r.message, "err")
            }
            dataVersion++
        }
    }

    suspend fun retryPendingPush() {
        when (val r = repo.load()) {
            is LoadResult.Fresh -> setStatus("Записи, внесённые без связи, отправлены.", "ok")
            is LoadResult.Error -> setStatus(r.message, "err")
            is LoadResult.Offline -> setStatus(r.message, "err")
            is LoadResult.Empty -> setStatus(r.message, "")
            is LoadResult.Unauthorized -> {
                loggedIn = false
                setStatus("Сессия истекла. Войдите снова.", "err")
            }
        }
        dataVersion++
    }

    // ---------- meters (Свет / Вода) ----------

    /**
     * Port of the web form validation (meterBind f_read.onsubmit).
     * A spike warning must be confirmed: call again with force=true.
     */
    fun addReading(sec: app.homemeters.android.ui.Section, date: String, value: Double, force: Boolean = false): AddReadingResult {
        val meter = meterOf(sec) ?: return AddReadingResult.Error("Нет такого счётчика.")
        if (date.isBlank()) return AddReadingResult.Error("Укажите дату.")
        val c = meterCalc(meter)
        val dp = if (meter.unit == "м³") 3 else 0
        val before = c.r.filter { Dates.parseUtc(it.date) < Dates.parseUtc(date) }.lastOrNull()
        val after = c.r.firstOrNull { Dates.parseUtc(it.date) > Dates.parseUtc(date) }
        if (before != null && value < before.value) {
            return AddReadingResult.Error(
                "Меньше показания от ${fd(before.date)} (${fmt(before.value, dp)}). Проверьте число.",
            )
        }
        if (after != null && value > after.value) {
            return AddReadingResult.Error(
                "Больше показания от ${fd(after.date)} (${fmt(after.value, dp)}). Проверьте дату или число.",
            )
        }
        val daily = c.daily
        if (before != null && daily != null && daily > 0 && !force && !spikeConfirmPending) {
            val days = ((Dates.parseUtc(date) - Dates.parseUtc(before.date)) / Dates.DAY_MS).coerceAtLeast(1)
            val rate = (value - before.value) / days
            if (rate > daily * 5) {
                spikeConfirmPending = true
                val times = fmt(rate / daily)
                return AddReadingResult.SpikeWarning(
                    "Это ${fmt(rate, if (dp > 0) 3 else 1)} ${meter.unit} в день — в $times раз больше обычного. Если всё верно, добавьте показание ещё раз.",
                )
            }
        }
        spikeConfirmPending = false
        commit("Показание добавлено.") { s ->
            val m = meterOfState(s, sec)
            val readings = m.readings.filter { it.date != date } + Reading(date, value)
            s.copy(meters = s.meters.withMeter(sec, m.copy(readings = readings)))
        }
        return AddReadingResult.Ok
    }

    fun deleteReading(sec: app.homemeters.android.ui.Section, date: String) {
        commit("Показание удалено.") { s ->
            val m = meterOfState(s, sec)
            s.copy(meters = s.meters.withMeter(sec, m.copy(readings = m.readings.filter { it.date != date })))
        }
    }

    fun saveTariff(
        sec: app.homemeters.android.ui.Section,
        price: Double,
        base: Double,
        norm: Double,
        abs: Double,
        nk: Boolean,
        since: String,
        fix: Boolean,
    ): String? {
        badDate(since)?.let { return it }
        commit("Тариф сохранён.") { s ->
            val m = meterOfState(s, sec)
            s.copy(meters = s.meters.withMeter(sec, m.withTariff(price, base, abs, since, fix).copy(norm = norm, nk = nk)))
        }
        return null
    }

    fun deleteTariffHistory(sec: app.homemeters.android.ui.Section, date: String, abschlag: Boolean) {
        commit("Запись истории удалена.") { s ->
            val m = meterOfState(s, sec)
            s.copy(meters = s.meters.withMeter(sec, if (abschlag) m.withoutAbschlag(date) else m.withoutTariff(date)))
        }
    }

    private fun badDate(date: String): String? {
        val ok = Regex("""\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])""").matches(date)
        return if (ok) null else "Дата в виде ГГГГ-ММ-ДД."
    }

    // ---------- oil ----------

    fun addOilMeasure(date: String, cm: Double): String? {
        val oil = repo.state.oil
        if (date.isBlank()) return "Укажите дату."
        if (oil.heightCm > 0 && cm > oil.heightCm) {
            return "Больше высоты бака (${fmt(oil.heightCm)} см). Проверьте число или настройки бака."
        }
        commit("Замер добавлен.") { s ->
            val o = s.oil
            val entries = o.entries.filter { !(it.d == date && it.cm != null) } + OilEntry(d = date, cm = cm)
            s.copy(oil = o.copy(entries = entries))
        }
        return null
    }

    fun addOilFill(date: String, liters: Double, eur: Double): String? {
        if (date.isBlank()) return "Укажите дату."
        commit("Заправка записана.") { s ->
            val o = s.oil
            s.copy(oil = o.copy(entries = o.entries + OilEntry(d = date, l = liters, eur = eur)))
        }
        return null
    }

    fun deleteOilEntry(entry: OilEntry) {
        commit("Запись удалена.") { s ->
            s.copy(oil = s.oil.copy(entries = s.oil.entries.filterNot { it == entry }))
        }
    }

    fun saveTank(tankL: Double, heightCm: Double, nk: Boolean) {
        commit("Бак сохранён.") { s ->
            s.copy(oil = s.oil.copy(tankL = tankL, heightCm = heightCm, nk = nk))
        }
    }

    // ---------- payments (Аренда / Nebenkosten) ----------

    fun addPayment(sec: app.homemeters.android.ui.Section, date: String, amount: Double, note: String): String? {
        if (date.isBlank()) return "Укажите дату."
        commit("Платёж добавлен.") { s ->
            val acc = accountOf(s, sec)
            val updated = acc.copy(payments = acc.payments + Payment(d = date, eur = amount, note = note.trim()))
            withAccount(s, sec, updated)
        }
        return null
    }

    fun deletePayment(sec: app.homemeters.android.ui.Section, payment: Payment) {
        commit("Платёж удалён.") { s ->
            val acc = accountOf(s, sec)
            val updated = acc.copy(payments = acc.payments.filterNot { it == payment })
            withAccount(s, sec, updated)
        }
    }

    fun markPaid(sec: app.homemeters.android.ui.Section) {
        val acc = repo.state.let { accountOf(it, sec) }
        val amount = acc.monthly
        val d = Dates.today()
        val note = (if (sec == app.homemeters.android.ui.Section.RENT) "Miete " else "Vorauszahlung ") +
            monthLabel(Dates.nowK())
        val newPayment = Payment(d = d, eur = amount, note = note)
        commit(
            "Оплата отмечена.",
            mutate = { s ->
                val a = accountOf(s, sec)
                withAccount(s, sec, a.copy(payments = a.payments + newPayment))
            },
            onSaved = {
                // one-shot undo, like the web
                setStatus("Оплата отмечена. Сохранено.", "ok", "Отменить") {
                    commit("Отметка оплаты отменена.") { s ->
                        val a = accountOf(s, sec)
                        withAccount(s, sec, a.copy(payments = a.payments.filterNot { it == newPayment }))
                    }
                }
            },
        )
    }

    fun saveMonthly(sec: app.homemeters.android.ui.Section, monthly: Double, since: String) {
        commit("Сохранено.") { s ->
            val acc = accountOf(s, sec)
            withAccount(s, sec, acc.copy(monthly = monthly, since = since))
        }
    }

    // ---------- helpers ----------

    private fun meterOf(sec: app.homemeters.android.ui.Section) =
        when (sec) {
            app.homemeters.android.ui.Section.POWER -> repo.state.meters.power
            app.homemeters.android.ui.Section.WATER -> repo.state.meters.water
            else -> null
        }

    private fun meterOfState(s: app.homemeters.shared.model.HomeState, sec: app.homemeters.android.ui.Section) =
        when (sec) {
            app.homemeters.android.ui.Section.POWER -> s.meters.power
            app.homemeters.android.ui.Section.WATER -> s.meters.water
            else -> s.meters.power
        }

    private fun app.homemeters.shared.model.Meters.withMeter(
        sec: app.homemeters.android.ui.Section,
        meter: app.homemeters.shared.model.Meter,
    ) = when (sec) {
        app.homemeters.android.ui.Section.POWER -> copy(power = meter)
        app.homemeters.android.ui.Section.WATER -> copy(water = meter)
        else -> this
    }

    private fun accountOf(s: app.homemeters.shared.model.HomeState, sec: app.homemeters.android.ui.Section) =
        if (sec == app.homemeters.android.ui.Section.NK) s.nk else s.rent

    private fun withAccount(
        s: app.homemeters.shared.model.HomeState,
        sec: app.homemeters.android.ui.Section,
        acc: app.homemeters.shared.model.PaymentAccount,
    ) = if (sec == app.homemeters.android.ui.Section.NK) s.copy(nk = acc) else s.copy(rent = acc)

    private fun monthLabel(k: Int): String = app.homemeters.shared.calc.ymLabel(k)

    private fun fd(date: String): String {
        val p = date.split('-')
        if (p.size != 3) return date
        return p[2] + "." + p[1] + "." + p[0].takeLast(2)
    }

    private fun loginError(status: Int) = when (status) {
        401 -> "Не подошёл логин или пароль. Попробуйте ещё раз."
        0 -> "Нет связи с сервером. Проверьте интернет."
        503 -> "Сервер ещё настраивается: не задан SESSION_SECRET или база. Смотрите README."
        else -> "Сервер сейчас не отвечает. Попробуйте через минуту."
    }

    private fun registerError(status: Int) = when (status) {
        400 -> "Логин — 3–64 символа (буквы, цифры, точка, дефис, @ или +), пароль — от 6 знаков."
        409 -> "Такой логин уже занят. Выберите другой."
        0 -> "Нет связи с сервером. Проверьте интернет."
        503 -> "Сервер ещё настраивается: не задан SESSION_SECRET или база. Смотрите README."
        else -> "Сервер сейчас не отвечает. Попробуйте через минуту."
    }
}

private const val PREF_THEME = "theme_mode"
private const val LOCAL_MSG = "Без аккаунта: данные хранятся только на этом телефоне. Создайте аккаунт в Настройках — всё перенесётся на сервер."
private const val PREF_HEATING = "heating_types"
private const val NOT_SAVED_MSG =
    "Сохранение пока не включено: записи нового источника появятся вместе с обновлённой веб-версией."

/** Result of the add-reading validation (spike warnings need a second tap, like the web). */
sealed interface AddReadingResult {
    data object Ok : AddReadingResult
    data class Error(val message: String) : AddReadingResult
    data class SpikeWarning(val message: String) : AddReadingResult
}

/** Days left hint shared by screens. */
fun daysLeftHint(daysLeft: Double?): String? = daysLeft?.let { d ->
    val n = d.roundToInt()
    if (n < 45) "Пора заказывать: $n " + pluralDays(n) else "Хватит на $n " + pluralDays(n)
}

fun pluralDays(n: Int): String {
    val a = abs(n) % 100
    val m = a % 10
    return if (a > 10 && a < 20) "дней" else if (m == 1) "день" else if (m in 2..4) "дня" else "дней"
}
