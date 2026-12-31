package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.billing.ClaimFiles
import com.sunlightjetrans.henrypoc.billing.InpatientCostSyncs
import com.sunlightjetrans.henrypoc.billing.OnlineClaims
import com.sunlightjetrans.henrypoc.billing.PaymentMachine
import com.sunlightjetrans.henrypoc.billing.SimulatedOnlineClaims
import com.sunlightjetrans.henrypoc.billing.SimulatedPaymentMachine
import com.sunlightjetrans.henrypoc.billing.billingModule
import com.sunlightjetrans.henrypoc.billing.checkFacilityCriteria
import com.sunlightjetrans.henrypoc.billing.followPaymentRoute
import com.sunlightjetrans.henrypoc.billing.importInpatientCosts
import com.sunlightjetrans.henrypoc.billing.prepareCostCalendar
import com.sunlightjetrans.henrypoc.billing.processInvoiceBatchItem
import com.sunlightjetrans.henrypoc.billing.recalculateInpatientCosts
import com.sunlightjetrans.henrypoc.billing.recordAdministrationCost
import com.sunlightjetrans.henrypoc.billing.requestInpatientCosts
import com.sunlightjetrans.henrypoc.billing.requestOutpatientCosts
import com.sunlightjetrans.henrypoc.billing.reviewDpcCoding
import com.sunlightjetrans.henrypoc.billing.reviewInpatientInvoices
import com.sunlightjetrans.henrypoc.billing.reviewInpatientOrder
import com.sunlightjetrans.henrypoc.billing.reviewOutpatientAccounting
import com.sunlightjetrans.henrypoc.billing.reviewPatientInvoices
import com.sunlightjetrans.henrypoc.billing.suspendHeldReceipts
import com.sunlightjetrans.henrypoc.billing.writeOutsideVisitRemarks
import com.sunlightjetrans.henrypoc.billing.writePrescriptionRemarks
import com.sunlightjetrans.henrypoc.common.FileStorage
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.JobHandlers
import com.sunlightjetrans.henrypoc.common.LocalFileStorage
import com.sunlightjetrans.henrypoc.common.QueueWorker
import com.sunlightjetrans.henrypoc.common.Schedule
import com.sunlightjetrans.henrypoc.common.Scheduler
import com.sunlightjetrans.henrypoc.common.Topic
import com.sunlightjetrans.henrypoc.karte.AiAssistant
import com.sunlightjetrans.henrypoc.karte.IdentityProvider
import com.sunlightjetrans.henrypoc.karte.QualificationVerifier
import com.sunlightjetrans.henrypoc.karte.SetupKey
import com.sunlightjetrans.henrypoc.karte.SimulatedAiAssistant
import com.sunlightjetrans.henrypoc.karte.SimulatedIdentityProvider
import com.sunlightjetrans.henrypoc.karte.SimulatedQualificationVerifier
import com.sunlightjetrans.henrypoc.karte.karteModule
import com.sunlightjetrans.henrypoc.order.ElectronicPrescriptionService
import com.sunlightjetrans.henrypoc.order.HpkiAuthenticator
import com.sunlightjetrans.henrypoc.order.SimulatedElectronicPrescriptionService
import com.sunlightjetrans.henrypoc.order.SimulatedHpkiAuthenticator
import com.sunlightjetrans.henrypoc.order.addInitialOrderMasters
import com.sunlightjetrans.henrypoc.order.adjustMealsToDischarge
import com.sunlightjetrans.henrypoc.order.orderModule
import io.ktor.server.application.*
import io.ktor.server.config.ApplicationConfig
import java.nio.file.Path
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger

/** 外部のサービスと、設定から作るもの。外部のサービスは、すべてアプリの中の代わりの実装で動かす */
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
    single<AiAssistant> { get<SimulatedAiAssistant>() }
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
                Topic.入院の内容変更 to listOf(adjustMealsToDischarge, prepareCostCalendar, reviewDpcCoding, writeOutsideVisitRemarks, reviewInpatientInvoices),
                Topic.投与の実施 to listOf(recordAdministrationCost),
                Topic.施設基準の毎月の確認 to listOf(checkFacilityCriteria),
                Topic.入院費用の毎日の取り込み to listOf(requestInpatientCosts),
                Topic.入院費用の取り込み to listOf(importInpatientCosts),
                Topic.入院費用の再計算 to listOf(recalculateInpatientCosts, reviewInpatientInvoices),
                Topic.患者の負担の変更 to listOf(reviewPatientInvoices),
                Topic.患者の保険の変更 to listOf(suspendHeldReceipts),
                Topic.事故の支払方法の変更 to listOf(followPaymentRoute),
                Topic.入院一括処理 to listOf(processInvoiceBatchItem),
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
