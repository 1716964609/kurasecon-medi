package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.billing.ClaimFiles
import com.sunlightjetrans.kurasecon.medi.billing.InpatientCostSyncs
import com.sunlightjetrans.kurasecon.medi.billing.OnlineClaims
import com.sunlightjetrans.kurasecon.medi.billing.PaymentMachine
import com.sunlightjetrans.kurasecon.medi.billing.SimulatedOnlineClaims
import com.sunlightjetrans.kurasecon.medi.billing.SimulatedPaymentMachine
import com.sunlightjetrans.kurasecon.medi.billing.billingModule
import com.sunlightjetrans.kurasecon.medi.billing.checkFacilityCriteria
import com.sunlightjetrans.kurasecon.medi.billing.followPaymentRoute
import com.sunlightjetrans.kurasecon.medi.billing.importInpatientCosts
import com.sunlightjetrans.kurasecon.medi.billing.prepareCostCalendar
import com.sunlightjetrans.kurasecon.medi.billing.processInvoiceBatchItem
import com.sunlightjetrans.kurasecon.medi.billing.recalculateInpatientCosts
import com.sunlightjetrans.kurasecon.medi.billing.recordAdministrationCost
import com.sunlightjetrans.kurasecon.medi.billing.requestInpatientCosts
import com.sunlightjetrans.kurasecon.medi.billing.requestOutpatientCosts
import com.sunlightjetrans.kurasecon.medi.billing.reviewAnsweredHint
import com.sunlightjetrans.kurasecon.medi.billing.reviewDpcCoding
import com.sunlightjetrans.kurasecon.medi.billing.reviewInpatientHints
import com.sunlightjetrans.kurasecon.medi.billing.reviewInpatientInvoices
import com.sunlightjetrans.kurasecon.medi.billing.reviewInpatientOrder
import com.sunlightjetrans.kurasecon.medi.billing.reviewOutpatientAccounting
import com.sunlightjetrans.kurasecon.medi.billing.reviewPatientHints
import com.sunlightjetrans.kurasecon.medi.billing.reviewPatientInvoices
import com.sunlightjetrans.kurasecon.medi.billing.reviewRewrittenRecords
import com.sunlightjetrans.kurasecon.medi.billing.suspendHeldReceipts
import com.sunlightjetrans.kurasecon.medi.billing.writeOutsideVisitRemarks
import com.sunlightjetrans.kurasecon.medi.billing.writePrescriptionRemarks
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.JobHandlers
import com.sunlightjetrans.kurasecon.medi.common.LocalFileStorage
import com.sunlightjetrans.kurasecon.medi.common.QueueWorker
import com.sunlightjetrans.kurasecon.medi.common.Schedule
import com.sunlightjetrans.kurasecon.medi.common.Scheduler
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.karte.AiAssistant
import com.sunlightjetrans.kurasecon.medi.karte.AiUsage
import com.sunlightjetrans.kurasecon.medi.karte.IdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.QualificationVerifier
import com.sunlightjetrans.kurasecon.medi.karte.SetupKey
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedAiAssistant
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedQualificationVerifier
import com.sunlightjetrans.kurasecon.medi.karte.aiLimits
import com.sunlightjetrans.kurasecon.medi.karte.chooseAiAssistant
import com.sunlightjetrans.kurasecon.medi.karte.karteModule
import com.sunlightjetrans.kurasecon.medi.order.ElectronicPrescriptionService
import com.sunlightjetrans.kurasecon.medi.order.HpkiAuthenticator
import com.sunlightjetrans.kurasecon.medi.order.SimulatedElectronicPrescriptionService
import com.sunlightjetrans.kurasecon.medi.order.SimulatedHpkiAuthenticator
import com.sunlightjetrans.kurasecon.medi.order.addInitialOrderMasters
import com.sunlightjetrans.kurasecon.medi.order.adjustMealsToDischarge
import com.sunlightjetrans.kurasecon.medi.order.orderModule
import io.ktor.server.application.*
import io.ktor.server.config.ApplicationConfig
import java.nio.file.Path
import java.sql.DriverManager
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger

/** 外部のサービスと、設定から作るもの。外部のサービスは、アプリの中の代わりの実装で動かす。AI だけは、鍵を渡すと本物になる */
private fun outsideModule(config: ApplicationConfig) = module {
    single { SetupKey(config.property("setup.key").getString()) }
    single {
        val file = config.propertyOrNull("simulator.identityFile")?.getString()?.let(Path::of)
        val iterations = config.propertyOrNull("simulator.passwordIterations")?.getString()?.toInt() ?: 210_000
        SimulatedIdentityProvider(file, iterations)
    }
    single<IdentityProvider> { get<SimulatedIdentityProvider>() }
    single { SimulatedQualificationVerifier() }
    single<QualificationVerifier> { get<SimulatedQualificationVerifier>() }
    single { SimulatedAiAssistant() }
    single<AiAssistant> { chooseAiAssistant(config, get<SimulatedAiAssistant>()) }
    single {
        AiUsage(aiLimits(config)) {
            val database = DatabaseSettings(config)
            DriverManager.getConnection(database.url, database.user, database.password)
        }
    }
    single<HpkiAuthenticator> { SimulatedHpkiAuthenticator() }
    single { SimulatedElectronicPrescriptionService() }
    single<ElectronicPrescriptionService> { get<SimulatedElectronicPrescriptionService>() }
    single { SimulatedPaymentMachine() }
    single<PaymentMachine> { get<SimulatedPaymentMachine>() }
    single { SimulatedOnlineClaims() }
    single<OnlineClaims> { get<SimulatedOnlineClaims>() }
    single<FileStorage> {
        LocalFileStorage(Path.of(config.property("simulator.fileDirectory").getString()), config.property("simulator.maxFileBytes").getString().toLong())
    }
    single {
        JobHandlers(
            mapOf(
                Topic.医療機関の登録 to listOf(addInitialOrderMasters),
                Topic.診察終了 to listOf(requestOutpatientCosts),
                Topic.外来会計の内容変更 to listOf(reviewOutpatientAccounting),
                Topic.オーダーの内容変更 to listOf(writePrescriptionRemarks, reviewInpatientOrder),
                Topic.入院の内容変更 to listOf(adjustMealsToDischarge, prepareCostCalendar, reviewDpcCoding, writeOutsideVisitRemarks, reviewInpatientInvoices, reviewInpatientHints),
                Topic.入院の記録の変更 to listOf(reviewRewrittenRecords),
                Topic.傷病名の変更 to listOf(reviewPatientHints),
                Topic.入院の手がかりへの答え to listOf(reviewAnsweredHint),
                Topic.投与の実施 to listOf(recordAdministrationCost),
                Topic.施設基準の毎月の確認 to listOf(checkFacilityCriteria),
                Topic.入院費用の毎日の取り込み to listOf(requestInpatientCosts),
                Topic.入院費用の取り込み to listOf(importInpatientCosts),
                Topic.入院費用の再計算 to listOf(recalculateInpatientCosts, reviewInpatientInvoices),
                Topic.患者の負担の変更 to listOf(reviewPatientInvoices),
                Topic.患者の保険の変更 to listOf(suspendHeldReceipts),
                Topic.事故の支払方法の変更 to listOf(followPaymentRoute),
                Topic.入院一括処理 to listOf(processInvoiceBatchItem(get())),
                Topic.請求ファイル作成 to listOf(JobHandler { id -> get<ClaimFiles>().make(id) }),
            ),
        )
    }
    single { QueueWorker(get()) }
    single { Scheduler(listOf(Schedule(Topic.施設基準の毎月の確認) { it.toLocalDate().withDayOfMonth(1) }, Schedule(Topic.入院費用の毎日の取り込み, InpatientCostSyncs::dueDate))) }
}

internal fun appModules(config: ApplicationConfig): List<Module> = listOf(outsideModule(config), karteModule, orderModule, billingModule)

fun Application.configureKoin() {
    install(Koin) {
        slf4jLogger()
        modules(appModules(environment.config))
    }
}
