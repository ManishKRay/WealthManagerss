package com.example.data.security

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class LocalSnapshotInfo(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

object VaultCryptoManager {
    private const val MAGIC_HEADER = "DHANV256" // 8 bytes
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val MAX_LOCAL_SNAPSHOTS = 5

    private const val PIN_HASH_V2_PREFIX = "pbkdf2_v2:"

    fun hashPin(pin: String): String {
        if (pin.isBlank()) return ""
        val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        spec.clearPassword()
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$PIN_HASH_V2_PREFIX$saltB64:$hashB64"
    }

    fun isLegacyPinHash(storedHash: String): Boolean {
        return storedHash.isNotEmpty() && !storedHash.startsWith(PIN_HASH_V2_PREFIX)
    }

    fun verifyPinHash(pin: String, storedHash: String): Boolean {
        if (pin.isBlank() || storedHash.isBlank()) return false
        return if (storedHash.startsWith(PIN_HASH_V2_PREFIX)) {
            runCatching {
                val parts = storedHash.removePrefix(PIN_HASH_V2_PREFIX).split(":")
                if (parts.size != 2) return false
                val salt = Base64.decode(parts[0], Base64.NO_WRAP)
                val expected = Base64.decode(parts[1], Base64.NO_WRAP)
                val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                val actual = factory.generateSecret(spec).encoded
                spec.clearPassword()
                MessageDigest.isEqual(actual, expected)
            }.getOrDefault(false)
        } else {
            // Backward compatibility for legacy v1 SHA-256 hashes (migrated to v2 on successful verify)
            val md = MessageDigest.getInstance("SHA-256")
            val actualHex = md.digest("DhanVault_PinSalt_v1:$pin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                actualHex.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun encryptAes256Gcm(plaintext: ByteArray, password: String): ByteArray {
        require(password.length >= 4) { "Backup password/PIN must be at least 4 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
        val secretKey = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plaintext)

        val headerBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        val out = ByteBuffer.allocate(headerBytes.size + salt.size + iv.size + cipherBytes.size)
        out.put(headerBytes)
        out.put(salt)
        out.put(iv)
        out.put(cipherBytes)
        return out.array()
    }

    fun decryptAes256Gcm(encrypted: ByteArray, password: String): ByteArray {
        val headerBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        require(encrypted.size > headerBytes.size + SALT_LEN + IV_LEN + 16) {
            "Invalid or corrupted encrypted vault file."
        }
        val header = String(encrypted, 0, headerBytes.size, Charsets.US_ASCII)
        require(header == MAGIC_HEADER) { "File is not a valid Wealth Manager AES-256 backup." }

        val offsetSalt = headerBytes.size
        val offsetIv = offsetSalt + SALT_LEN
        val offsetCipher = offsetIv + IV_LEN

        val salt = encrypted.copyOfRange(offsetSalt, offsetIv)
        val iv = encrypted.copyOfRange(offsetIv, offsetCipher)
        val cipherBytes = encrypted.copyOfRange(offsetCipher, encrypted.size)

        val secretKey = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherBytes)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun getSnapshotsDir(context: Context): File {
        val dir = File(context.filesDir, "encrypted_backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listLocalSnapshots(context: Context): List<LocalSnapshotInfo> {
        val dir = getSnapshotsDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".wealthmanager") || it.name.endsWith(".dhanvault")) }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                LocalSnapshotInfo(
                    fileName = it.name,
                    filePath = it.absolutePath,
                    sizeBytes = it.length(),
                    lastModifiedMillis = it.lastModified()
                )
            } ?: emptyList()
    }

    suspend fun createEncryptedPayload(context: Context, db: AppDatabase, password: String): ByteArray =
        withContext(Dispatchers.IO) {
            val root = JSONObject()
            root.put("schemaVersion", 1)
            root.put("exportedAtMillis", System.currentTimeMillis())

            val attachmentMap = JSONObject()
            fun embedAttachment(path: String?): String? {
                if (path.isNullOrBlank()) return null
                val file = File(path)
                if (file.exists() && file.length() <= 2_500_000L) {
                    val key = file.name
                    if (!attachmentMap.has(key)) {
                        attachmentMap.put(key, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                    }
                    return key
                }
                return null
            }

            // Bank accounts
            val banksArr = JSONArray()
            db.bankAccountDao().getAllOnce().forEach { b ->
                banksArr.put(JSONObject().apply {
                    put("id", b.id)
                    put("bankCode", b.bankCode)
                    put("bankName", b.bankName)
                    put("accountLabel", b.accountLabel)
                    put("last4Digits", b.last4Digits)
                    put("accountType", b.accountType)
                    put("balance", b.balance)
                    put("creditLimit", b.creditLimit)
                    put("statementDay", b.statementDay)
                    put("dueDay", b.dueDay)
                    put("interestSlabsSpec", b.interestSlabsSpec)
                    put("profileTag", b.profileTag)
                    put("familyMember", b.familyMember)
                    put("nomineeName", b.nomineeName)
                    put("nomineeRelation", b.nomineeRelation)
                    put("createdAt", b.createdAt)
                })
            }
            root.put("bankAccounts", banksArr)

            // Transactions
            val txArr = JSONArray()
            db.transactionDao().getAllOnce().forEach { t ->
                txArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("type", t.type)
                    put("amount", t.amount)
                    put("category", t.category)
                    put("merchantOrNote", t.merchantOrNote)
                    put("dateMillis", t.dateMillis)
                    put("accountId", t.accountId)
                    put("toAccountId", t.toAccountId)
                    put("receiptKey", embedAttachment(t.receiptPath) ?: JSONObject.NULL)
                    put("referenceId", t.referenceId)
                    put("profileTag", t.profileTag)
                    put("familyMember", t.familyMember)
                    put("tripName", t.tripName)
                    put("tags", t.tags)
                    put("reimbursementStatus", t.reimbursementStatus)
                })
            }
            root.put("transactions", txArr)

            // Budgets
            val budgetArr = JSONArray()
            db.budgetDao().getAllOnce().forEach { b ->
                budgetArr.put(JSONObject().apply {
                    put("id", b.id)
                    put("category", b.category)
                    put("monthlyLimit", b.monthlyLimit)
                    put("profileTag", b.profileTag)
                })
            }
            root.put("budgets", budgetArr)

            // Investments
            val invArr = JSONArray()
            db.investmentDao().getAllOnce().forEach { i ->
                invArr.put(JSONObject().apply {
                    put("id", i.id)
                    put("assetClass", i.assetClass)
                    put("name", i.name)
                    put("bankOrInstitutionCode", i.bankOrInstitutionCode)
                    put("bankOrInstitutionName", i.bankOrInstitutionName)
                    put("linkedBankAccountId", i.linkedBankAccountId)
                    put("tickerOrSchemeCode", i.tickerOrSchemeCode)
                    put("investedAmount", i.investedAmount)
                    put("currentValue", i.currentValue)
                    put("units", i.units)
                    put("avgBuyPrice", i.avgBuyPrice)
                    put("currentUnitPrice", i.currentUnitPrice)
                    put("interestRate", i.interestRate)
                    put("compoundingFrequency", i.compoundingFrequency)
                    put("startDateMillis", i.startDateMillis)
                    put("maturityDateMillis", i.maturityDateMillis)
                    put("monthlySipAmount", i.monthlySipAmount)
                    put("monthlyRentalIncome", i.monthlyRentalIncome)
                    put("profileTag", i.profileTag)
                    put("familyMember", i.familyMember)
                    put("nomineeName", i.nomineeName)
                    put("nomineeRelation", i.nomineeRelation)
                    put("notes", i.notes)
                })
            }
            root.put("investments", invArr)

            // Crypto
            val cryptoArr = JSONArray()
            db.cryptoDao().getAllOnce().forEach { c ->
                cryptoArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("coinId", c.coinId)
                    put("symbol", c.symbol)
                    put("coinName", c.coinName)
                    put("walletName", c.walletName)
                    put("publicAddress", c.publicAddress)
                    put("network", c.network)
                    put("destinationTag", c.destinationTag)
                    put("quantity", c.quantity)
                    put("avgBuyPriceInr", c.avgBuyPriceInr)
                    put("currentPriceInr", c.currentPriceInr)
                    put("currentPriceUsd", c.currentPriceUsd)
                    put("change24hPercent", c.change24hPercent)
                    put("stakingApy", c.stakingApy)
                    put("lastSyncedMillis", c.lastSyncedMillis)
                    put("profileTag", c.profileTag)
                    put("familyMember", c.familyMember)
                    put("nomineeName", c.nomineeName)
                    put("notes", c.notes)
                })
            }
            root.put("cryptoHoldings", cryptoArr)

            // Salary Members
            val memberArr = JSONArray()
            db.salaryMemberDao().getAllOnce().forEach { m ->
                memberArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("relation", m.relation)
                    put("designation", m.designation)
                    put("joiningDateMillis", m.joiningDateMillis)
                    put("targetEndDateMillis", m.targetEndDateMillis)
                    put("isDefaultSelf", m.isDefaultSelf)
                })
            }
            root.put("salaryMembers", memberArr)

            // Salary
            val salaryArr = JSONArray()
            db.salaryDao().getAllOnce().forEach { s ->
                salaryArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("memberName", s.memberName)
                    put("year", s.year)
                    put("month", s.month)
                    put("creditDateMillis", s.creditDateMillis)
                    put("basicPay", s.basicPay)
                    put("daPercent", s.daPercent)
                    put("hraPercent", s.hraPercent)
                    put("hraAmountOverride", s.hraAmountOverride)
                    put("taAmount", s.taAmount)
                    put("medicalAllowance", s.medicalAllowance)
                    put("employeeNpsPercent", s.employeeNpsPercent)
                    put("employerNpsPercent", s.employerNpsPercent)
                    put("tdsAmount", s.tdsAmount)
                    put("profTaxAmount", s.profTaxAmount)
                    put("gisInsAmount", s.gisInsAmount)
                    put("taxAndOtherDeductions", s.taxAndOtherDeductions)
                    put("slipKey", embedAttachment(s.slipImagePath) ?: JSONObject.NULL)
                    put("notes", s.notes)
                    put("profileTag", s.profileTag)
                })
            }
            root.put("salaryEntries", salaryArr)

            // DA Arrears
            val arrearArr = JSONArray()
            db.daArrearDao().getAllOnce().forEach { a ->
                arrearArr.put(JSONObject().apply {
                    put("id", a.id)
                    put("memberName", a.memberName)
                    put("eventTitle", a.eventTitle)
                    put("periodLabel", a.periodLabel)
                    put("monthsCovered", a.monthsCovered)
                    put("basicPayBasis", a.basicPayBasis)
                    put("receivedDaPercent", a.receivedDaPercent)
                    put("announcedDaPercent", a.announcedDaPercent)
                    put("status", a.status)
                    put("creditDateMillis", a.creditDateMillis)
                    put("employeeNpsPercent", a.employeeNpsPercent)
                    put("employerNpsPercent", a.employerNpsPercent)
                    put("grossArrearOverride", a.grossArrearOverride)
                    put("employeeNpsOverride", a.employeeNpsOverride)
                    put("employerNpsOverride", a.employerNpsOverride)
                })
            }
            root.put("daArrears", arrearArr)

            // Extra / Miscellaneous Incomes
            val extraArr = JSONArray()
            db.extraIncomeDao().getAllOnce().forEach { e ->
                extraArr.put(JSONObject().apply {
                    put("id", e.id)
                    put("memberName", e.memberName)
                    put("creditDateMillis", e.creditDateMillis)
                    put("amount", e.amount)
                    put("category", e.category)
                    put("description", e.description)
                    put("paymentModeOrBank", e.paymentModeOrBank)
                    put("isTaxable", e.isTaxable)
                    put("notes", e.notes)
                })
            }
            root.put("extraIncomes", extraArr)

            // Insurance Policies
            val insArr = JSONArray()
            db.insuranceDao().getAllOnce().forEach { p ->
                insArr.put(JSONObject().apply {
                    put("id", p.id)
                    put("policyType", p.policyType)
                    put("insurerName", p.insurerName)
                    put("planName", p.planName)
                    put("policyNumber", p.policyNumber)
                    put("sumAssured", p.sumAssured)
                    put("premiumAmount", p.premiumAmount)
                    put("premiumFrequency", p.premiumFrequency)
                    put("nextRenewalMillis", p.nextRenewalMillis)
                    put("coveredMember", p.coveredMember)
                    put("nomineeName", p.nomineeName)
                    put("nomineeRelation", p.nomineeRelation)
                    put("nomineeSharePercent", p.nomineeSharePercent)
                    put("policyKey", embedAttachment(p.policyImagePath) ?: JSONObject.NULL)
                    put("notes", p.notes)
                    put("profileTag", p.profileTag)
                })
            }
            root.put("insurancePolicies", insArr)

            // Lending
            val lendArr = JSONArray()
            db.lendingDao().getAllOnce().forEach { l ->
                lendArr.put(JSONObject().apply {
                    put("id", l.id)
                    put("personName", l.personName)
                    put("type", l.type)
                    put("principalAmount", l.principalAmount)
                    put("repaidAmount", l.repaidAmount)
                    put("interestRate", l.interestRate)
                    put("isRupeesPer100Mode", l.isRupeesPer100Mode)
                    put("startDateMillis", l.startDateMillis)
                    put("dueDateMillis", l.dueDateMillis)
                    put("notes", l.notes)
                })
            }
            root.put("lendingEntries", lendArr)

            // Recurring Bills / EMIs / SIPs
            val recArr = JSONArray()
            db.recurringItemDao().getAllOnce().forEach { r ->
                recArr.put(JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("type", r.type)
                    put("amount", r.amount)
                    put("category", r.category)
                    put("dayOfMonth", r.dayOfMonth)
                    put("accountId", r.accountId)
                    put("isActive", r.isActive)
                    put("lastLoggedMonthKey", r.lastLoggedMonthKey)
                    put("profileTag", r.profileTag)
                    put("notes", r.notes)
                })
            }
            root.put("recurringItems", recArr)

            // Active Loans
            val loansArr = JSONArray()
            db.loanDao().getAllOnce().forEach { l ->
                loansArr.put(JSONObject().apply {
                    put("id", l.id)
                    put("loanType", l.loanType)
                    put("lenderName", l.lenderName)
                    put("loanTitle", l.loanTitle)
                    put("accountNumber", l.accountNumber)
                    put("originalPrincipal", l.originalPrincipal)
                    put("outstandingPrincipal", l.outstandingPrincipal)
                    put("interestRate", l.interestRate)
                    put("emiAmount", l.emiAmount)
                    put("tenureMonths", l.tenureMonths)
                    put("paidInstallments", l.paidInstallments)
                    put("startDateMillis", l.startDateMillis)
                    put("emiDueDay", l.emiDueDay)
                    put("profileTag", l.profileTag)
                    put("familyMember", l.familyMember)
                    put("notes", l.notes)
                })
            }
            root.put("loans", loansArr)

            // Financial Goals
            val goalsArr = JSONArray()
            db.financialGoalDao().getAllOnce().forEach { g ->
                goalsArr.put(JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("category", g.category)
                    put("targetAmount", g.targetAmount)
                    put("savedAmount", g.savedAmount)
                    put("monthlyContribution", g.monthlyContribution)
                    put("targetDateMillis", g.targetDateMillis)
                    put("linkedAssetBucket", g.linkedAssetBucket)
                    put("priority", g.priority)
                    put("profileTag", g.profileTag)
                    put("familyMember", g.familyMember)
                    put("notes", g.notes)
                })
            }
            root.put("financialGoals", goalsArr)

            // Net Worth Monthly Snapshots
            val nwArr = JSONArray()
            db.netWorthSnapshotDao().getAllOnce().forEach { s ->
                nwArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("monthKey", s.monthKey)
                    put("recordedAtMillis", s.recordedAtMillis)
                    put("totalAssets", s.totalAssets)
                    put("totalLiabilities", s.totalLiabilities)
                    put("netWorth", s.netWorth)
                    put("banksTotal", s.banksTotal)
                    put("investmentsTotal", s.investmentsTotal)
                    put("cryptoTotal", s.cryptoTotal)
                    put("profileTag", s.profileTag)
                })
            }
            root.put("netWorthSnapshots", nwArr)

            // Subscriptions
            val subsArr = JSONArray()
            db.subscriptionDao().getAllOnce().forEach { s ->
                subsArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("category", s.category)
                    put("amount", s.amount)
                    put("billingCycle", s.billingCycle)
                    put("nextBillingMillis", s.nextBillingMillis)
                    put("paymentMethod", s.paymentMethod)
                    put("isActive", s.isActive)
                    put("notes", s.notes)
                })
            }
            root.put("subscriptions", subsArr)

            // Capital Gains & Dividends
            val cgArr = JSONArray()
            db.capitalGainDividendDao().getAllOnce().forEach { c ->
                cgArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("entryType", c.entryType)
                    put("assetName", c.assetName)
                    put("assetClass", c.assetClass)
                    put("buyDateMillis", c.buyDateMillis)
                    put("sellOrPayDateMillis", c.sellOrPayDateMillis)
                    put("buyValue", c.buyValue)
                    put("sellOrDividendValue", c.sellOrDividendValue)
                    put("financialYear", c.financialYear)
                    put("notes", c.notes)
                })
            }
            root.put("capitalGainsDividends", cgArr)

            // Maintenance Logs
            val maintArr = JSONArray()
            db.maintenanceLogDao().getAllOnce().forEach { m ->
                maintArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("assetCategory", m.assetCategory)
                    put("assetName", m.assetName)
                    put("serviceType", m.serviceType)
                    put("dateMillis", m.dateMillis)
                    put("amount", m.amount)
                    put("odometerKm", m.odometerKm)
                    put("fuelLiters", m.fuelLiters)
                    put("nextDueDateMillis", m.nextDueDateMillis)
                    put("notes", m.notes)
                })
            }
            root.put("maintenanceLogs", maintArr)

            // Document & Warranty Vault
            val docArr = JSONArray()
            db.documentVaultDao().getAllOnce().forEach { d ->
                docArr.put(JSONObject().apply {
                    put("id", d.id)
                    put("docType", d.docType)
                    put("title", d.title)
                    put("issuerOrBrand", d.issuerOrBrand)
                    put("referenceNumber", d.referenceNumber)
                    put("purchaseDateMillis", d.purchaseDateMillis)
                    put("expiryDateMillis", d.expiryDateMillis)
                    put("attachmentKey", embedAttachment(d.attachmentPath) ?: JSONObject.NULL)
                    put("notes", d.notes)
                })
            }
            root.put("documentVault", docArr)

            // Utility Services
            val utilArr = JSONArray()
            db.utilityServiceDao().getAllOnce().forEach { u ->
                utilArr.put(JSONObject().apply {
                    put("id", u.id)
                    put("name", u.name)
                    put("serviceType", u.serviceType)
                    put("unitLabel", u.unitLabel)
                    put("ratePerUnit", u.ratePerUnit)
                    put("monthlyRate", u.monthlyRate)
                    put("defaultDailyQty", u.defaultDailyQty)
                    put("isActive", u.isActive)
                    put("notes", u.notes)
                })
            }
            root.put("utilityServices", utilArr)

            // Utility Attendance
            val utilAttArr = JSONArray()
            db.utilityAttendanceDao().getAllOnce().forEach { a ->
                utilAttArr.put(JSONObject().apply {
                    put("id", a.id)
                    put("serviceId", a.serviceId)
                    put("dateKey", a.dateKey)
                    put("monthKey", a.monthKey)
                    put("quantity", a.quantity)
                    put("note", a.note)
                })
            }
            root.put("utilityAttendance", utilAttArr)

            // Sinking Funds
            val sinkArr = JSONArray()
            db.sinkingFundDao().getAllOnce().forEach { s ->
                sinkArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("category", s.category)
                    put("targetAmount", s.targetAmount)
                    put("savedAmount", s.savedAmount)
                    put("targetMonthYear", s.targetMonthYear)
                    put("notes", s.notes)
                })
            }
            root.put("sinkingFunds", sinkArr)

            // Member Spend Limits
            val mlimArr = JSONArray()
            db.memberSpendLimitDao().getAllOnce().forEach { m ->
                mlimArr.put(JSONObject().apply {
                    put("memberName", m.memberName)
                    put("monthlyLimit", m.monthlyLimit)
                })
            }
            root.put("memberSpendLimits", mlimArr)

            // Custom Categories
            val catArr = JSONArray()
            db.customCategoryDao().getAllOnce().forEach { c ->
                catArr.put(JSONObject().apply {
                    put("name", c.name)
                    put("colorArgb", c.colorArgb)
                    put("isHidden", c.isHidden)
                    put("isCustom", c.isCustom)
                    put("sortOrder", c.sortOrder)
                })
            }
            root.put("customCategories", catArr)

            // Bank Lockers
            val lockerArr = JSONArray()
            db.bankLockerDao().getAllOnce().forEach { l ->
                lockerArr.put(JSONObject().apply {
                    put("id", l.id)
                    put("bankName", l.bankName)
                    put("branchName", l.branchName)
                    put("lockerNumber", l.lockerNumber)
                    put("lockerSize", l.lockerSize)
                    put("annualRent", l.annualRent)
                    put("nextRentDueMillis", l.nextRentDueMillis)
                    put("securityDepositFd", l.securityDepositFd)
                    put("keyNumber", l.keyNumber)
                    put("holders", l.holders)
                    put("nomineeName", l.nomineeName)
                    put("nomineeRelation", l.nomineeRelation)
                    put("contentsSummary", l.contentsSummary)
                    put("lastVisitedMillis", l.lastVisitedMillis)
                    put("attachmentKey", embedAttachment(l.attachmentPath) ?: JSONObject.NULL)
                    put("notes", l.notes)
                })
            }
            root.put("bankLockers", lockerArr)

            // Real Estate Properties
            val propArr = JSONArray()
            db.propertyDao().getAllOnce().forEach { p ->
                propArr.put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("propertyType", p.propertyType)
                    put("ownershipStatus", p.ownershipStatus)
                    put("locationAddress", p.locationAddress)
                    put("areaValue", p.areaValue)
                    put("areaUnit", p.areaUnit)
                    put("purchasePrice", p.purchasePrice)
                    put("currentMarketValue", p.currentMarketValue)
                    put("purchaseDateMillis", p.purchaseDateMillis)
                    put("monthlyRentIncome", p.monthlyRentIncome)
                    put("tenantName", p.tenantName)
                    put("securityDepositHeld", p.securityDepositHeld)
                    put("monthlyMaintenance", p.monthlyMaintenance)
                    put("annualPropertyTax", p.annualPropertyTax)
                    put("nextTaxDueMillis", p.nextTaxDueMillis)
                    put("registryNumber", p.registryNumber)
                    put("owners", p.owners)
                    put("nomineeName", p.nomineeName)
                    put("nomineeRelation", p.nomineeRelation)
                    put("attachmentKey", embedAttachment(p.attachmentPath) ?: JSONObject.NULL)
                    put("notes", p.notes)
                })
            }
            root.put("properties", propArr)
            root.put("attachments", attachmentMap)

            encryptAes256Gcm(root.toString().toByteArray(Charsets.UTF_8), password)
        }

    suspend fun saveLocalEncryptedSnapshot(
        context: Context,
        db: AppDatabase,
        password: String
    ): LocalSnapshotInfo = withContext(Dispatchers.IO) {
        val encrypted = createEncryptedPayload(context, db, password)
        val dir = getSnapshotsDir(context)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "WealthManager_$stamp.wealthmanager")
        outFile.writeBytes(encrypted)

        // Retain only the newest 5 local rollback snapshots
        val all = dir.listFiles()
            ?.filter { it.name.endsWith(".wealthmanager") || it.name.endsWith(".dhanvault") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (all.size > MAX_LOCAL_SNAPSHOTS) {
            all.drop(MAX_LOCAL_SNAPSHOTS).forEach { it.delete() }
        }
        LocalSnapshotInfo(
            fileName = outFile.name,
            filePath = outFile.absolutePath,
            sizeBytes = outFile.length(),
            lastModifiedMillis = outFile.lastModified()
        )
    }

    suspend fun exportEncryptedToUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        password: String
    ): Long = withContext(Dispatchers.IO) {
        val encrypted = createEncryptedPayload(context, db, password)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(encrypted)
            stream.flush()
        } ?: throw IllegalStateException("Unable to open target document for backup.")
        encrypted.size.toLong()
    }

    suspend fun restoreFromEncryptedBytes(
        context: Context,
        db: AppDatabase,
        encrypted: ByteArray,
        password: String
    ): Int = withContext(Dispatchers.IO) {
        val decrypted = decryptAes256Gcm(encrypted, password)
        val root = JSONObject(String(decrypted, Charsets.UTF_8))

        val attachDir = File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }
        val attachmentsJson = root.optJSONObject("attachments")
        fun restoreAttachment(key: String?): String? {
            if (key.isNullOrBlank() || attachmentsJson == null || !attachmentsJson.has(key)) return null
            val b64 = attachmentsJson.optString(key, "")
            if (b64.isBlank()) return null
            val out = File(attachDir, key)
            out.writeBytes(Base64.decode(b64, Base64.DEFAULT))
            return out.absolutePath
        }

        // Clear existing tables & restore atomically
        db.bankAccountDao().deleteAll()
        db.transactionDao().deleteAll()
        db.budgetDao().deleteAll()
        db.investmentDao().deleteAll()
        db.cryptoDao().deleteAll()
        db.salaryMemberDao().deleteAll()
        db.salaryDao().deleteAll()
        db.daArrearDao().deleteAll()
        db.extraIncomeDao().deleteAll()
        db.insuranceDao().deleteAll()
        db.lendingDao().deleteAll()
        db.recurringItemDao().deleteAll()
        db.loanDao().deleteAll()
        db.financialGoalDao().deleteAll()
        db.netWorthSnapshotDao().deleteAll()
        db.subscriptionDao().deleteAll()
        db.capitalGainDividendDao().deleteAll()
        db.maintenanceLogDao().deleteAll()
        db.documentVaultDao().deleteAll()
        db.utilityServiceDao().deleteAll()
        db.utilityAttendanceDao().deleteAll()
        db.sinkingFundDao().deleteAll()
        db.memberSpendLimitDao().deleteAll()
        db.customCategoryDao().deleteAll()
        db.bankLockerDao().deleteAll()
        db.propertyDao().deleteAll()

        var restoredRecords = 0

        root.optJSONArray("bankAccounts")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.bankAccountDao().upsert(
                    BankAccountEntity(
                        id = o.optLong("id", 0),
                        bankCode = o.optString("bankCode", "CUSTOM"),
                        bankName = o.optString("bankName", "Bank"),
                        accountLabel = o.optString("accountLabel", "Account"),
                        last4Digits = o.optString("last4Digits", ""),
                        accountType = o.optString("accountType", "SAVINGS"),
                        balance = o.optDouble("balance", 0.0),
                        creditLimit = o.optDouble("creditLimit", 0.0),
                        statementDay = o.optInt("statementDay", 1),
                        dueDay = o.optInt("dueDay", 15),
                        interestSlabsSpec = o.optString("interestSlabsSpec", "100000:2.5;500000:3.5;MAX:5.0"),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        nomineeRelation = o.optString("nomineeRelation", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("transactions")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.transactionDao().upsert(
                    TransactionEntity(
                        id = o.optLong("id", 0),
                        type = o.optString("type", "EXPENSE"),
                        amount = o.optDouble("amount", 0.0),
                        category = o.optString("category", "General"),
                        merchantOrNote = o.optString("merchantOrNote", ""),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        accountId = o.optLong("accountId", 0),
                        toAccountId = o.optLong("toAccountId", 0),
                        receiptPath = restoreAttachment(o.optString("receiptKey", "").ifBlank { null }),
                        referenceId = o.optString("referenceId", ""),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        tripName = o.optString("tripName", ""),
                        tags = o.optString("tags", ""),
                        reimbursementStatus = o.optString("reimbursementStatus", "NONE")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("budgets")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.budgetDao().upsert(
                    BudgetEntity(
                        id = o.optLong("id", 0),
                        category = o.optString("category", "Food"),
                        monthlyLimit = o.optDouble("monthlyLimit", 0.0),
                        profileTag = o.optString("profileTag", "Personal")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("investments")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.investmentDao().upsert(
                    InvestmentEntity(
                        id = o.optLong("id", 0),
                        assetClass = o.optString("assetClass", "FD"),
                        name = o.optString("name", "Investment"),
                        bankOrInstitutionCode = o.optString("bankOrInstitutionCode", "SBI"),
                        bankOrInstitutionName = o.optString("bankOrInstitutionName", "SBI"),
                        linkedBankAccountId = o.optLong("linkedBankAccountId", 0),
                        tickerOrSchemeCode = o.optString("tickerOrSchemeCode", ""),
                        investedAmount = o.optDouble("investedAmount", 0.0),
                        currentValue = o.optDouble("currentValue", 0.0),
                        units = o.optDouble("units", 0.0),
                        avgBuyPrice = o.optDouble("avgBuyPrice", 0.0),
                        currentUnitPrice = o.optDouble("currentUnitPrice", 0.0),
                        interestRate = o.optDouble("interestRate", 7.0),
                        compoundingFrequency = o.optString("compoundingFrequency", "QUARTERLY"),
                        startDateMillis = o.optLong("startDateMillis", System.currentTimeMillis()),
                        maturityDateMillis = o.optLong("maturityDateMillis", 0L),
                        monthlySipAmount = o.optDouble("monthlySipAmount", 0.0),
                        monthlyRentalIncome = o.optDouble("monthlyRentalIncome", 0.0),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        nomineeRelation = o.optString("nomineeRelation", ""),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("cryptoHoldings")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.cryptoDao().upsert(
                    CryptoHoldingEntity(
                        id = o.optLong("id", 0),
                        coinId = o.optString("coinId", "bitcoin"),
                        symbol = o.optString("symbol", "BTC"),
                        coinName = o.optString("coinName", "Bitcoin"),
                        walletName = o.optString("walletName", "MetaMask"),
                        publicAddress = o.optString("publicAddress", ""),
                        network = o.optString("network", ""),
                        destinationTag = o.optString("destinationTag", ""),
                        quantity = o.optDouble("quantity", 0.0),
                        avgBuyPriceInr = o.optDouble("avgBuyPriceInr", 0.0),
                        currentPriceInr = o.optDouble("currentPriceInr", 0.0),
                        currentPriceUsd = o.optDouble("currentPriceUsd", 0.0),
                        change24hPercent = o.optDouble("change24hPercent", 0.0),
                        stakingApy = o.optDouble("stakingApy", 0.0),
                        lastSyncedMillis = o.optLong("lastSyncedMillis", 0L),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("salaryMembers")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.salaryMemberDao().upsert(
                    SalaryMemberEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name", "Self"),
                        relation = o.optString("relation", "Self"),
                        designation = o.optString("designation", ""),
                        joiningDateMillis = o.optLong("joiningDateMillis", 0L),
                        targetEndDateMillis = o.optLong("targetEndDateMillis", 0L),
                        isDefaultSelf = o.optBoolean("isDefaultSelf", false)
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("salaryEntries")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.salaryDao().upsert(
                    SalaryEntryEntity(
                        id = o.optLong("id", 0),
                        memberName = o.optString("memberName", "Self"),
                        year = o.optInt("year", 2025),
                        month = o.optInt("month", 1),
                        creditDateMillis = o.optLong("creditDateMillis", 0L),
                        basicPay = o.optDouble("basicPay", 0.0),
                        daPercent = o.optDouble("daPercent", 53.0),
                        hraPercent = o.optDouble("hraPercent", 20.0),
                        hraAmountOverride = o.optDouble("hraAmountOverride", -1.0),
                        taAmount = o.optDouble("taAmount", 0.0),
                        medicalAllowance = o.optDouble("medicalAllowance", 0.0),
                        employeeNpsPercent = o.optDouble("employeeNpsPercent", 10.0),
                        employerNpsPercent = o.optDouble("employerNpsPercent", 14.0),
                        tdsAmount = o.optDouble("tdsAmount", 0.0),
                        profTaxAmount = o.optDouble("profTaxAmount", 0.0),
                        gisInsAmount = o.optDouble("gisInsAmount", 0.0),
                        taxAndOtherDeductions = o.optDouble("taxAndOtherDeductions", 0.0),
                        slipImagePath = restoreAttachment(o.optString("slipKey", "").ifBlank { null }),
                        notes = o.optString("notes", ""),
                        profileTag = o.optString("profileTag", "Personal")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("daArrears")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.daArrearDao().upsert(
                    DaArrearEntity(
                        id = o.optLong("id", 0),
                        memberName = o.optString("memberName", "Self"),
                        eventTitle = o.optString("eventTitle", "DA Arrear"),
                        periodLabel = o.optString("periodLabel", ""),
                        monthsCovered = o.optInt("monthsCovered", 3),
                        basicPayBasis = o.optDouble("basicPayBasis", 0.0),
                        receivedDaPercent = o.optDouble("receivedDaPercent", 50.0),
                        announcedDaPercent = o.optDouble("announcedDaPercent", 53.0),
                        status = o.optString("status", "PENDING"),
                        creditDateMillis = o.optLong("creditDateMillis", 0L),
                        employeeNpsPercent = o.optDouble("employeeNpsPercent", 10.0),
                        employerNpsPercent = o.optDouble("employerNpsPercent", 14.0),
                        grossArrearOverride = o.optDouble("grossArrearOverride", -1.0),
                        employeeNpsOverride = o.optDouble("employeeNpsOverride", -1.0),
                        employerNpsOverride = o.optDouble("employerNpsOverride", -1.0)
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("extraIncomes")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.extraIncomeDao().upsert(
                    ExtraIncomeEntity(
                        id = o.optLong("id", 0),
                        memberName = o.optString("memberName", "Self"),
                        creditDateMillis = o.optLong("creditDateMillis", System.currentTimeMillis()),
                        amount = o.optDouble("amount", 0.0),
                        category = o.optString("category", "Honorarium"),
                        description = o.optString("description", ""),
                        paymentModeOrBank = o.optString("paymentModeOrBank", ""),
                        isTaxable = o.optBoolean("isTaxable", true),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("insurancePolicies")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.insuranceDao().upsert(
                    InsurancePolicyEntity(
                        id = o.optLong("id", 0),
                        policyType = o.optString("policyType", "HEALTH"),
                        insurerName = o.optString("insurerName", ""),
                        planName = o.optString("planName", ""),
                        policyNumber = o.optString("policyNumber", ""),
                        sumAssured = o.optDouble("sumAssured", 0.0),
                        premiumAmount = o.optDouble("premiumAmount", 0.0),
                        premiumFrequency = o.optString("premiumFrequency", "ANNUAL"),
                        nextRenewalMillis = o.optLong("nextRenewalMillis", System.currentTimeMillis()),
                        coveredMember = o.optString("coveredMember", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        nomineeRelation = o.optString("nomineeRelation", ""),
                        nomineeSharePercent = o.optInt("nomineeSharePercent", 100),
                        policyImagePath = restoreAttachment(o.optString("policyKey", "").ifBlank { null }),
                        notes = o.optString("notes", ""),
                        profileTag = o.optString("profileTag", "Personal")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("lendingEntries")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.lendingDao().upsert(
                    LendingEntryEntity(
                        id = o.optLong("id", 0),
                        personName = o.optString("personName", ""),
                        type = o.optString("type", "LENT"),
                        principalAmount = o.optDouble("principalAmount", 0.0),
                        repaidAmount = o.optDouble("repaidAmount", 0.0),
                        interestRate = o.optDouble("interestRate", 0.0),
                        isRupeesPer100Mode = o.optBoolean("isRupeesPer100Mode", false),
                        startDateMillis = o.optLong("startDateMillis", System.currentTimeMillis()),
                        dueDateMillis = o.optLong("dueDateMillis", 0L),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("recurringItems")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.recurringItemDao().upsert(
                    RecurringItemEntity(
                        id = o.optLong("id", 0),
                        title = o.optString("title", "Bill"),
                        type = o.optString("type", "EXPENSE"),
                        amount = o.optDouble("amount", 0.0),
                        category = o.optString("category", "Bills & Utilities"),
                        dayOfMonth = o.optInt("dayOfMonth", 5),
                        accountId = o.optLong("accountId", 0L),
                        isActive = o.optBoolean("isActive", true),
                        lastLoggedMonthKey = o.optString("lastLoggedMonthKey", ""),
                        profileTag = o.optString("profileTag", "Personal"),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("loans")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.loanDao().upsert(
                    LoanEntity(
                        id = o.optLong("id", 0),
                        loanType = o.optString("loanType", "HOME"),
                        lenderName = o.optString("lenderName", "Bank"),
                        loanTitle = o.optString("loanTitle", ""),
                        accountNumber = o.optString("accountNumber", ""),
                        originalPrincipal = o.optDouble("originalPrincipal", 0.0),
                        outstandingPrincipal = o.optDouble("outstandingPrincipal", 0.0),
                        interestRate = o.optDouble("interestRate", 8.5),
                        emiAmount = o.optDouble("emiAmount", 0.0),
                        tenureMonths = o.optInt("tenureMonths", 120),
                        paidInstallments = o.optInt("paidInstallments", 0),
                        startDateMillis = o.optLong("startDateMillis", System.currentTimeMillis()),
                        emiDueDay = o.optInt("emiDueDay", 5),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("financialGoals")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.financialGoalDao().upsert(
                    FinancialGoalEntity(
                        id = o.optLong("id", 0),
                        title = o.optString("title", "Goal"),
                        category = o.optString("category", "EMERGENCY"),
                        targetAmount = o.optDouble("targetAmount", 0.0),
                        savedAmount = o.optDouble("savedAmount", 0.0),
                        monthlyContribution = o.optDouble("monthlyContribution", 0.0),
                        targetDateMillis = o.optLong("targetDateMillis", 0L),
                        linkedAssetBucket = o.optString("linkedAssetBucket", "MANUAL"),
                        priority = o.optString("priority", "HIGH"),
                        profileTag = o.optString("profileTag", "Personal"),
                        familyMember = o.optString("familyMember", "Self"),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("netWorthSnapshots")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.netWorthSnapshotDao().upsert(
                    NetWorthSnapshotEntity(
                        id = o.optLong("id", 0),
                        monthKey = o.optString("monthKey", ""),
                        recordedAtMillis = o.optLong("recordedAtMillis", System.currentTimeMillis()),
                        totalAssets = o.optDouble("totalAssets", 0.0),
                        totalLiabilities = o.optDouble("totalLiabilities", 0.0),
                        netWorth = o.optDouble("netWorth", 0.0),
                        banksTotal = o.optDouble("banksTotal", 0.0),
                        investmentsTotal = o.optDouble("investmentsTotal", 0.0),
                        cryptoTotal = o.optDouble("cryptoTotal", 0.0),
                        profileTag = o.optString("profileTag", "Personal")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("subscriptions")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.subscriptionDao().upsert(
                    SubscriptionEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name", "Subscription"),
                        category = o.optString("category", "OTT & Streaming"),
                        amount = o.optDouble("amount", 0.0),
                        billingCycle = o.optString("billingCycle", "MONTHLY"),
                        nextBillingMillis = o.optLong("nextBillingMillis", System.currentTimeMillis()),
                        paymentMethod = o.optString("paymentMethod", ""),
                        isActive = o.optBoolean("isActive", true),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("capitalGainsDividends")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.capitalGainDividendDao().upsert(
                    CapitalGainDividendEntity(
                        id = o.optLong("id", 0),
                        entryType = o.optString("entryType", "CAPITAL_GAIN"),
                        assetName = o.optString("assetName", "Asset"),
                        assetClass = o.optString("assetClass", "EQUITY_MF"),
                        buyDateMillis = o.optLong("buyDateMillis", 0L),
                        sellOrPayDateMillis = o.optLong("sellOrPayDateMillis", System.currentTimeMillis()),
                        buyValue = o.optDouble("buyValue", 0.0),
                        sellOrDividendValue = o.optDouble("sellOrDividendValue", 0.0),
                        financialYear = o.optString("financialYear", ""),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("maintenanceLogs")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.maintenanceLogDao().upsert(
                    MaintenanceLogEntity(
                        id = o.optLong("id", 0),
                        assetCategory = o.optString("assetCategory", "VEHICLE"),
                        assetName = o.optString("assetName", "Vehicle"),
                        serviceType = o.optString("serviceType", "FUEL"),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        amount = o.optDouble("amount", 0.0),
                        odometerKm = o.optDouble("odometerKm", 0.0),
                        fuelLiters = o.optDouble("fuelLiters", 0.0),
                        nextDueDateMillis = o.optLong("nextDueDateMillis", 0L),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("documentVault")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.documentVaultDao().upsert(
                    DocumentVaultEntity(
                        id = o.optLong("id", 0),
                        docType = o.optString("docType", "WARRANTY"),
                        title = o.optString("title", "Document"),
                        issuerOrBrand = o.optString("issuerOrBrand", ""),
                        referenceNumber = o.optString("referenceNumber", ""),
                        purchaseDateMillis = o.optLong("purchaseDateMillis", System.currentTimeMillis()),
                        expiryDateMillis = o.optLong("expiryDateMillis", 0L),
                        attachmentPath = restoreAttachment(o.optString("attachmentKey", "").takeIf { it.isNotBlank() && it != "null" }),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("utilityServices")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.utilityServiceDao().upsert(
                    UtilityServiceEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name", "Utility"),
                        serviceType = o.optString("serviceType", "PER_UNIT"),
                        unitLabel = o.optString("unitLabel", "L"),
                        ratePerUnit = o.optDouble("ratePerUnit", 0.0),
                        monthlyRate = o.optDouble("monthlyRate", 0.0),
                        defaultDailyQty = o.optDouble("defaultDailyQty", 1.0),
                        isActive = o.optBoolean("isActive", true),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("utilityAttendance")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.utilityAttendanceDao().upsert(
                    UtilityAttendanceEntity(
                        id = o.optLong("id", 0),
                        serviceId = o.optLong("serviceId", 0),
                        dateKey = o.optString("dateKey", ""),
                        monthKey = o.optString("monthKey", ""),
                        quantity = o.optDouble("quantity", 1.0),
                        note = o.optString("note", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("sinkingFunds")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.sinkingFundDao().upsert(
                    SinkingFundEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name", "Bucket"),
                        category = o.optString("category", "FESTIVAL"),
                        targetAmount = o.optDouble("targetAmount", 0.0),
                        savedAmount = o.optDouble("savedAmount", 0.0),
                        targetMonthYear = o.optString("targetMonthYear", ""),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("memberSpendLimits")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                val name = o.optString("memberName", "")
                if (name.isNotBlank()) {
                    db.memberSpendLimitDao().upsert(
                        MemberSpendLimitEntity(
                            memberName = name,
                            monthlyLimit = o.optDouble("monthlyLimit", 0.0)
                        )
                    )
                    restoredRecords++
                }
            }
        }

        root.optJSONArray("customCategories")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                val name = o.optString("name", "")
                if (name.isNotBlank()) {
                    db.customCategoryDao().upsert(
                        CustomCategoryEntity(
                            name = name,
                            colorArgb = o.optLong("colorArgb", 0xFF0EA5E9L),
                            isHidden = o.optBoolean("isHidden", false),
                            isCustom = o.optBoolean("isCustom", true),
                            sortOrder = o.optInt("sortOrder", 100)
                        )
                    )
                    restoredRecords++
                }
            }
        }

        root.optJSONArray("bankLockers")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.bankLockerDao().upsert(
                    BankLockerEntity(
                        id = o.optLong("id", 0),
                        bankName = o.optString("bankName", "Bank"),
                        branchName = o.optString("branchName", ""),
                        lockerNumber = o.optString("lockerNumber", ""),
                        lockerSize = o.optString("lockerSize", "MEDIUM"),
                        annualRent = o.optDouble("annualRent", 0.0),
                        nextRentDueMillis = o.optLong("nextRentDueMillis", 0L),
                        securityDepositFd = o.optDouble("securityDepositFd", 0.0),
                        keyNumber = o.optString("keyNumber", ""),
                        holders = o.optString("holders", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        nomineeRelation = o.optString("nomineeRelation", ""),
                        contentsSummary = o.optString("contentsSummary", ""),
                        lastVisitedMillis = o.optLong("lastVisitedMillis", 0L),
                        attachmentPath = restoreAttachment(o.optString("attachmentKey", "").takeIf { it.isNotBlank() && it != "null" }),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        root.optJSONArray("properties")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val o = arr.getJSONObject(idx)
                db.propertyDao().upsert(
                    PropertyEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name", "Property"),
                        propertyType = o.optString("propertyType", "RESIDENTIAL_FLAT"),
                        ownershipStatus = o.optString("ownershipStatus", "SELF_OCCUPIED"),
                        locationAddress = o.optString("locationAddress", ""),
                        areaValue = o.optDouble("areaValue", 0.0),
                        areaUnit = o.optString("areaUnit", "Sq.Ft"),
                        purchasePrice = o.optDouble("purchasePrice", 0.0),
                        currentMarketValue = o.optDouble("currentMarketValue", 0.0),
                        purchaseDateMillis = o.optLong("purchaseDateMillis", 0L),
                        monthlyRentIncome = o.optDouble("monthlyRentIncome", 0.0),
                        tenantName = o.optString("tenantName", ""),
                        securityDepositHeld = o.optDouble("securityDepositHeld", 0.0),
                        monthlyMaintenance = o.optDouble("monthlyMaintenance", 0.0),
                        annualPropertyTax = o.optDouble("annualPropertyTax", 0.0),
                        nextTaxDueMillis = o.optLong("nextTaxDueMillis", 0L),
                        registryNumber = o.optString("registryNumber", ""),
                        owners = o.optString("owners", "Self"),
                        nomineeName = o.optString("nomineeName", ""),
                        nomineeRelation = o.optString("nomineeRelation", ""),
                        attachmentPath = restoreAttachment(o.optString("attachmentKey", "").takeIf { it.isNotBlank() && it != "null" }),
                        notes = o.optString("notes", "")
                    )
                )
                restoredRecords++
            }
        }

        restoredRecords
    }

    suspend fun restoreFromUri(context: Context, db: AppDatabase, uri: Uri, password: String): Int =
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected backup file.")
            restoreFromEncryptedBytes(context, db, bytes, password)
        }

    data class CompactCloudBackupPayload(
        val encryptedBase64: String,
        val sizeBytes: Long,
        val recordCount: Int
    )

    private fun gzipBytes(input: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(input) }
        return bos.toByteArray()
    }

    private fun gunzipIfNeeded(input: ByteArray): ByteArray {
        if (input.size >= 2 && input[0] == 0x1F.toByte() && input[1] == 0x8B.toByte()) {
            return GZIPInputStream(ByteArrayInputStream(input)).use { it.readBytes() }
        }
        return input
    }

    /**
     * Builds a GZIP-compressed AES-256-GCM encrypted Base64 snapshot of all Room tables
     * (excluding binary image attachments so the encrypted payload stays compact under Firestore's 1 MB limit).
     */
    suspend fun createCompactCloudBackupBase64(
        context: Context,
        db: AppDatabase,
        password: String
    ): CompactCloudBackupPayload = withContext(Dispatchers.IO) {
        val fullEncrypted = createEncryptedPayload(context, db, password)
        val rawJsonBytes = decryptAes256Gcm(fullEncrypted, password)
        val root = JSONObject(String(rawJsonBytes, Charsets.UTF_8))
        // Strip binary attachments from cloud JSON so backup stays lightweight (~10–120 KB)
        root.remove("attachments")
        var totalRecords = 0
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = root.optJSONArray(k)
            if (arr != null) totalRecords += arr.length()
        }
        val compressed = gzipBytes(root.toString().toByteArray(Charsets.UTF_8))
        val reEncrypted = encryptAes256Gcm(compressed, password)
        val b64 = Base64.encodeToString(reEncrypted, Base64.NO_WRAP)
        CompactCloudBackupPayload(
            encryptedBase64 = b64,
            sizeBytes = reEncrypted.size.toLong(),
            recordCount = totalRecords
        )
    }

    /**
     * Decrypts a compact cloud Base64 snapshot (supports both GZIP-compressed and raw JSON payloads)
     * and restores all records into Room.
     */
    suspend fun restoreFromCompactCloudBackupBase64(
        context: Context,
        db: AppDatabase,
        encryptedBase64: String,
        password: String
    ): Int = withContext(Dispatchers.IO) {
        val encBytes = Base64.decode(encryptedBase64, Base64.NO_WRAP)
        val decrypted = decryptAes256Gcm(encBytes, password)
        val plainJsonBytes = gunzipIfNeeded(decrypted)
        val reWrapped = encryptAes256Gcm(plainJsonBytes, password)
        restoreFromEncryptedBytes(context, db, reWrapped, password)
    }
}
