/* eslint-disable */
import * as types from './graphql';



/**
 * Map of all GraphQL operations in the project.
 *
 * This map has several performance disadvantages:
 * 1. It is not tree-shakeable, so it will include all operations in the project.
 * 2. It is not minifiable, so the string of a GraphQL query will be multiple times inside the bundle.
 * 3. It does not support dead code elimination, so it will add unused operations.
 *
 * Therefore it is highly recommended to use the babel or swc plugin for production.
 * Learn more about it here: https://the-guild.dev/graphql/codegen/plugins/presets/preset-client#reducing-bundle-size
 */
type Documents = {
    "\n  mutation StartGuideAi {\n    startGuideAi\n  }\n": typeof types.StartGuideAiDocument,
    "\n  mutation VerifyDemoPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n": typeof types.VerifyDemoPerformerDocument,
    "\n  mutation Logout($refreshToken: String!) {\n    logout(refreshToken: $refreshToken)\n  }\n": typeof types.LogoutDocument,
    "\n  mutation RefreshLogin($refreshToken: String!) {\n    refreshLogin(refreshToken: $refreshToken) {\n      accessToken\n    }\n  }\n": typeof types.RefreshLoginDocument,
    "\n  query Home {\n    home {\n      staff {\n        id\n        name\n        role\n        occupation\n      }\n      medicalInstitution {\n        name\n      }\n    }\n  }\n": typeof types.HomeDocument,
    "\n  mutation Login($email: String!, $password: String!, $otp: String!) {\n    login(email: $email, password: $password, otp: $otp) {\n      accessToken\n      refreshToken\n      medicalInstitutions {\n        id\n        name\n      }\n    }\n  }\n": typeof types.LoginDocument,
    "\n  query PatientBand($patientId: Long!, $today: Date!) {\n    patient(id: $patientId) {\n      age\n      hasSameName\n      alerts {\n        ...PatientAlerts\n      }\n      patient {\n        ...PatientBasics\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n      }\n    }\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.PatientBandDocument,
    "\n  mutation RegisterTrafficAccident(\n    $patientId: Long!\n    $input: TrafficAccidentInput!\n    $accidentInsuranceId: Long\n    $acceptsSameDate: Boolean\n  ) {\n    registerTrafficAccident(\n      patientId: $patientId\n      input: $input\n      accidentInsuranceId: $accidentInsuranceId\n      acceptsSameDate: $acceptsSameDate\n    ) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.RegisterTrafficAccidentDocument,
    "\n  mutation ChangeTrafficAccident($id: Long!, $input: TrafficAccidentInput!) {\n    changeTrafficAccident(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.ChangeTrafficAccidentDocument,
    "\n  query AutoInsurers {\n    autoInsurers {\n      id\n      name\n    }\n  }\n": typeof types.AutoInsurersDocument,
    "\n  mutation RegisterAutoInsurer($input: AutoInsurerInput!) {\n    registerAutoInsurer(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterAutoInsurerDocument,
    "\n  mutation AddAccidentInsurer($accidentId: Long!, $input: AccidentInsurerInput!) {\n    addAccidentInsurer(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.AddAccidentInsurerDocument,
    "\n  mutation ChangeAccidentInsurer($id: Long!, $input: AccidentInsurerInput!) {\n    changeAccidentInsurer(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.ChangeAccidentInsurerDocument,
    "\n  mutation RegisterDisclosureConsent($accidentId: Long!, $input: DisclosureConsentInput!) {\n    registerDisclosureConsent(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.RegisterDisclosureConsentDocument,
    "\n  mutation RecordInsurerContact($accidentId: Long!, $input: InsurerContactInput!) {\n    recordInsurerContact(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.RecordInsurerContactDocument,
    "\n  query TrafficAccidentList {\n    trafficAccidentList(limit: 500) {\n      hasMore\n      accidents {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n        }\n        accident {\n          id\n          accidentDate\n          status\n        }\n        route {\n          insurerName\n          route {\n            method\n          }\n        }\n        tasks {\n          kind\n          message\n          days\n        }\n      }\n    }\n  }\n": typeof types.TrafficAccidentListDocument,
    "\n  fragment CertificateFields on AccidentCertificateView {\n    doctorName\n    certificate {\n      id\n      version\n      status\n      doctorId\n      periodStart\n      periodEnd\n      treatmentStartedOn\n      inpatientFrom\n      inpatientTo\n      inpatientDays\n      outpatientFrom\n      outpatientTo\n      outpatientActualDays\n      course\n      findings\n      initialConsciousness\n      preExisting\n      fixationKind\n      fixationFrom\n      fixationTo\n      attendantReason\n      attendantFrom\n      attendantTo\n      residualDisability\n      outcome\n      healedOn\n      confirmedAt\n    }\n    diseases {\n      patientDiseaseId\n      displayName\n      startedOn\n    }\n  }\n": typeof types.CertificateFieldsFragmentDoc,
    "\n  fragment FindingFields on ResidualDisabilityFinding {\n    kind\n    site\n    movement\n    passiveRight\n    passiveLeft\n    activeRight\n    activeLeft\n    description\n  }\n": typeof types.FindingFieldsFragmentDoc,
    "\n  fragment ResidualCertificateFields on ResidualCertificateView {\n    doctorName\n    needsRevision\n    certificate {\n      id\n      version\n      status\n      symptomFixedOn\n      occupation\n      diseaseNames\n      inpatientDays\n      outpatientActualDays\n      preExisting\n      subjectiveSymptoms\n      objectiveFindings\n      prospect\n      confirmedAt\n      handedOn\n      handedTo\n    }\n    findings {\n      ...FindingFields\n    }\n  }\n": typeof types.ResidualCertificateFieldsFragmentDoc,
    "\n  fragment TrafficAccidentFields on TrafficAccidentView {\n    calculatedTotal\n    notices\n    accident {\n      id\n      patientId\n      status\n      accidentDate\n      accidentTime\n      firstVisitOn\n      workRelation\n      situation\n      counterpart\n      policeReport\n      place\n      injuredSite\n      previousInstitution\n      previousFirstVisitOn\n      memo\n      endedOn\n      endedBy\n      endChangedReason\n    }\n    routes {\n      insuranceName\n      insurerName\n      explainedByName\n      route {\n        id\n        method\n        startDate\n        endDate\n        endReason\n        endNote\n        correctionNote\n        coveredRange\n        explainedOn\n        illnessReportStatus\n        illnessReportOn\n        copaymentPayer\n        trafficAccidentInsurerId\n      }\n    }\n    insurers {\n      accidentInsurer {\n        id\n        autoInsurerId\n        role\n        claimNumber\n        policyNumber\n        contactPerson\n        contactPhone\n      }\n      autoInsurer {\n        name\n      }\n    }\n    consents {\n      insurerName\n      documents\n      consent {\n        id\n        trafficAccidentInsurerId\n        consentedOn\n        signer\n        revokedOn\n      }\n    }\n    contacts {\n      insurerName\n      staffName\n      contact {\n        id\n        contactedAt\n        direction\n        kind\n        content\n      }\n    }\n    certificates {\n      ...CertificateFields\n    }\n    residualCertificates {\n      ...ResidualCertificateFields\n    }\n    deadlines {\n      kind\n      lastDay\n      daysLeft\n    }\n  }\n": typeof types.TrafficAccidentFieldsFragmentDoc,
    "\n  query PatientTrafficAccidents($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      ...TrafficAccidentFields\n    }\n  }\n": typeof types.PatientTrafficAccidentsDocument,
    "\n  fragment AmountFields on StatementAmounts {\n    technical\n    medicine\n    examination\n    other\n    total\n  }\n": typeof types.AmountFieldsFragmentDoc,
    "\n  fragment AccidentMonthFields on AccidentMonth {\n    treatmentMonth\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    isOngoing\n    billedAmount\n    insurerName\n    revisedAmount\n    difference\n    amounts {\n      ...AmountFields\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    route {\n      id\n      method\n      startDate\n      endDate\n      patientTrafficAccidentId\n      copaymentPayer\n      trafficAccidentInsurerId\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      insurerPaidAmount\n      balance\n    }\n    statement {\n      ...StatementFields\n    }\n    collection {\n      paidAmount\n      remainingAmount\n      overpaidAmount\n      needsHandling\n      lateDays\n      delay\n      payments {\n        amount\n        isCanceled\n        payment {\n          id\n          paidOn\n        }\n      }\n    }\n  }\n": typeof types.AccidentMonthFieldsFragmentDoc,
    "\n  fragment StatementFields on AccidentStatement {\n    id\n    version\n    status\n    purpose\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    technicalPoints\n    medicinePoints\n    technicalUnitPrice\n    medicineUnitPrice\n    technicalRatePercent\n    examinationAmount\n    billedAmount\n    sentOn\n    dueOn\n    needsRevision\n    accidentPaymentRouteId\n    accidentCertificateId\n    trafficAccidentInsurerId\n    shortfallHandling\n    shortfallReason\n  }\n": typeof types.StatementFieldsFragmentDoc,
    "\n  query AccidentMonths($accidentId: Long!) {\n    accidentMonths(accidentId: $accidentId) {\n      ...AccidentMonthFields\n    }\n  }\n": typeof types.AccidentMonthsDocument,
    "\n  query PatientAccidentDates($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n        accidentDate\n      }\n    }\n  }\n": typeof types.PatientAccidentDatesDocument,
    "\n  query PrepareAccidentCertificate($accidentId: Long!, $from: Date!, $to: Date!) {\n    prepareAccidentCertificate(accidentId: $accidentId, from: $from, to: $to) {\n      certificate {\n        id\n        status\n        doctorId\n        periodStart\n        periodEnd\n        treatmentStartedOn\n        inpatientDays\n        outpatientActualDays\n        course\n        findings\n        initialConsciousness\n        preExisting\n        fixationKind\n        fixationFrom\n        fixationTo\n        attendantReason\n        attendantFrom\n        attendantTo\n        residualDisability\n        outcome\n        healedOn\n      }\n      diseases {\n        patientDiseaseId\n      }\n      previous {\n        certificate {\n          periodStart\n          course\n        }\n      }\n      recorded {\n        inpatientDays\n        outpatientActualDays\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n": typeof types.PrepareAccidentCertificateDocument,
    "\n  mutation SaveAccidentCertificate($accidentId: Long!, $id: Long, $input: AccidentCertificateInput!) {\n    saveAccidentCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n": typeof types.SaveAccidentCertificateDocument,
    "\n  mutation ConfirmAccidentCertificate($id: Long!) {\n    confirmAccidentCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmAccidentCertificateDocument,
    "\n  query AccidentCertificateDocument($id: Long!) {\n    accidentCertificate(id: $id) {\n      ...CertificateDocumentFields\n    }\n  }\n": typeof types.AccidentCertificateDocumentDocument,
    "\n  fragment CertificateDocumentFields on AccidentCertificateDocument {\n    patientName\n    patientBirthDate\n    patientAddress\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    certificate {\n      ...CertificateFields\n    }\n  }\n": typeof types.CertificateDocumentFieldsFragmentDoc,
    "\n  mutation EndAccidentTreatment(\n    $accidentId: Long!\n    $status: PatientTrafficAccidentStatus!\n    $on: Date!\n    $changedReason: String\n  ) {\n    endAccidentTreatment(accidentId: $accidentId, status: $status, on: $on, changedReason: $changedReason) {\n      notices\n    }\n  }\n": typeof types.EndAccidentTreatmentDocument,
    "\n  mutation ResumeAccidentTreatment($accidentId: Long!, $reason: String!) {\n    resumeAccidentTreatment(accidentId: $accidentId, reason: $reason) {\n      notices\n    }\n  }\n": typeof types.ResumeAccidentTreatmentDocument,
    "\n  query PrepareResidualCertificate($accidentId: Long!) {\n    prepareResidualCertificate(accidentId: $accidentId) {\n      certificate {\n        id\n        status\n        occupation\n        diseaseNames\n        inpatientDays\n        outpatientActualDays\n        preExisting\n        subjectiveSymptoms\n        objectiveFindings\n        prospect\n        symptomFixedOn\n      }\n      findings {\n        ...FindingFields\n      }\n      accidentDate\n      recorded {\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n": typeof types.PrepareResidualCertificateDocument,
    "\n  mutation SaveResidualCertificate($accidentId: Long!, $id: Long, $input: ResidualCertificateInput!) {\n    saveResidualCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n": typeof types.SaveResidualCertificateDocument,
    "\n  mutation ConfirmResidualCertificate($id: Long!) {\n    confirmResidualCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmResidualCertificateDocument,
    "\n  mutation RecordResidualHandover(\n    $id: Long!\n    $to: ResidualDisabilityCertificateHandedTo!\n    $on: Date!\n    $accidentInsurerId: Long\n  ) {\n    recordResidualCertificateHandover(id: $id, to: $to, on: $on, accidentInsurerId: $accidentInsurerId) {\n      certificate {\n        id\n      }\n    }\n  }\n": typeof types.RecordResidualHandoverDocument,
    "\n  query ResidualCertificateDocument($id: Long!) {\n    residualCertificate(id: $id) {\n      accidentDate\n      patientName\n      patientBirthDate\n      patientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      certificate {\n        ...ResidualCertificateFields\n      }\n    }\n  }\n": typeof types.ResidualCertificateDocumentDocument,
    "\n  query InsurerClaims {\n    insurerClaims {\n      isLate\n      claimNumber\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      accident {\n        id\n      }\n      insurer {\n        id\n        name\n      }\n      month {\n        ...AccidentMonthFields\n      }\n    }\n  }\n": typeof types.InsurerClaimsDocument,
    "\n  mutation ConfirmAccidentStatements($inputs: [AccidentStatementInput!]!) {\n    confirmAccidentStatements(inputs: $inputs) {\n      paymentRouteId\n      scope\n      periodStart\n      reasons\n    }\n  }\n": typeof types.ConfirmAccidentStatementsDocument,
    "\n  mutation CancelInsurerPayment($id: Long!) {\n    cancelInsurerPayment(id: $id) {\n      payment {\n        id\n      }\n    }\n  }\n": typeof types.CancelInsurerPaymentDocument,
    "\n  mutation RecordIllnessReport($routeId: Long!, $on: Date!) {\n    recordIllnessReport(routeId: $routeId, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.RecordIllnessReportDocument,
    "\n  mutation RevokeDisclosureConsent($id: Long!, $on: Date!) {\n    revokeDisclosureConsent(id: $id, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.RevokeDisclosureConsentDocument,
    "\n  mutation RegisterInsurerPayment($input: InsurerPaymentInput!) {\n    registerInsurerPayment(input: $input) {\n      payment {\n        id\n      }\n    }\n  }\n": typeof types.RegisterInsurerPaymentDocument,
    "\n  mutation SettleStatementDifference($id: Long!, $handling: AccidentStatementShortfallHandling!, $reason: String!) {\n    settleStatementDifference(id: $id, handling: $handling, reason: $reason) {\n      id\n    }\n  }\n": typeof types.SettleStatementDifferenceDocument,
    "\n  mutation DecidePaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    decidePaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.DecidePaymentRouteDocument,
    "\n  mutation SwitchPaymentRoute(\n    $accidentId: Long!\n    $startDate: Date!\n    $input: PaymentRouteInput!\n    $reason: AccidentPaymentRouteEndReason!\n    $note: String\n  ) {\n    switchPaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input, reason: $reason, note: $note) {\n      accident {\n        id\n      }\n    }\n  }\n": typeof types.SwitchPaymentRouteDocument,
    "\n  query PreviewRouteSwitch($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    previewRouteSwitch(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      blockers\n      accountings {\n        date\n        paidAmount\n        isSettledInBatch\n      }\n      calendars {\n        calendar {\n          yearMonth\n          isLocked\n        }\n        dates\n        paidAmount\n      }\n      statements {\n        hasRest\n        statement {\n          id\n          periodStart\n          periodEnd\n        }\n      }\n    }\n  }\n": typeof types.PreviewRouteSwitchDocument,
    "\n  query PreviewAccidentStatement($input: AccidentStatementInput!) {\n    previewAccidentStatement(input: $input) {\n      ...AccidentStatementViewFields\n    }\n  }\n": typeof types.PreviewAccidentStatementDocument,
    "\n  query AccidentStatement($id: Long!) {\n    accidentStatement(id: $id) {\n      ...AccidentStatementViewFields\n    }\n  }\n": typeof types.AccidentStatementDocument,
    "\n  mutation ConfirmAccidentStatement($input: AccidentStatementInput!) {\n    confirmAccidentStatement(input: $input) {\n      statement {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmAccidentStatementDocument,
    "\n  mutation CancelAccidentStatement($id: Long!) {\n    cancelAccidentStatement(id: $id) {\n      id\n    }\n  }\n": typeof types.CancelAccidentStatementDocument,
    "\n  mutation RecordStatementSent($id: Long!, $on: Date!) {\n    recordStatementSent(id: $id, on: $on) {\n      id\n    }\n  }\n": typeof types.RecordStatementSentDocument,
    "\n  mutation ChangeStatementDueDate($id: Long!, $on: Date!) {\n    changeStatementDueDate(id: $id, on: $on) {\n      id\n    }\n  }\n": typeof types.ChangeStatementDueDateDocument,
    "\n  query StatementCertificate($id: Long!, $accidentInsurerId: Long) {\n    accidentCertificate(id: $id, accidentInsurerId: $accidentInsurerId) {\n      ...CertificateDocumentFields\n    }\n  }\n": typeof types.StatementCertificateDocument,
    "\n  fragment AccidentStatementViewFields on AccidentStatementView {\n    amounts {\n      ...AmountFields\n    }\n    statement {\n      ...StatementFields\n      autoLiabilityStandardId\n    }\n    header {\n      recipientName\n      recipientDepartment\n      contactPerson\n      claimNumber\n      policyNumber\n      patientName\n      patientNumber\n      patientBirthDate\n      accidentDate\n      diseaseNames\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n    }\n    lines {\n      categoryCode\n      name\n      remark\n      statementColumn\n      points\n      amount\n      times\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      balance\n    }\n    feeInvoice {\n      ...InvoiceFields\n    }\n  }\n": typeof types.AccidentStatementViewFieldsFragmentDoc,
    "\n  query InsurerMailings($ids: [Long!]!) {\n    insurerMailings(statementIds: $ids) {\n      recipientName\n      recipientDepartment\n      recipientPostalCode\n      recipientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      totalAmount\n      statements {\n        ...AccidentStatementViewFields\n      }\n      certificates {\n        ...CertificateDocumentFields\n      }\n    }\n  }\n": typeof types.InsurerMailingsDocument,
    "\n  mutation AdministerManually($taskId: Long!, $input: ManualAdministrationInput!) {\n    administerManually(taskId: $taskId, input: $input) {\n      status\n    }\n  }\n": typeof types.AdministerManuallyDocument,
    "\n  mutation SkipTask($taskId: Long!, $reason: String!) {\n    skipTask(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n": typeof types.SkipTaskDocument,
    "\n  mutation CancelAdministration($taskId: Long!, $reason: String!) {\n    cancelAdministration(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n": typeof types.CancelAdministrationDocument,
    "\n  query AdministrationHistory($orderId: Long!) {\n    administrationHistory(orderId: $orderId) {\n      event\n      occurredAt\n      staffName\n      note\n      verifiedByBarcode\n      rpNumber\n      task {\n        ...TaskFields\n      }\n    }\n  }\n": typeof types.AdministrationHistoryDocument,
    "\n  fragment TaskFields on Task {\n    id\n    orderId\n    scheduledDate\n    scheduledTime\n    timing\n  }\n": typeof types.TaskFieldsFragmentDoc,
    "\n  fragment AdministrationFields on AdministrationRecord {\n    performedAt\n    verifiedByBarcode\n    comment\n  }\n": typeof types.AdministrationFieldsFragmentDoc,
    "\n  mutation PrintCode($kind: BarcodeLabelKind!, $patientId: Long!, $date: Date!, $taskIds: [Long!]) {\n    printLabels(kind: $kind, patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        code\n      }\n    }\n  }\n": typeof types.PrintCodeDocument,
    "\n  query PerformerVerification {\n    home {\n      staff {\n        performerVerifiedAt\n      }\n    }\n  }\n": typeof types.PerformerVerificationDocument,
    "\n  mutation VerifyPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n": typeof types.VerifyPerformerDocument,
    "\n  query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {\n    verifyAdministration(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n": typeof types.VerifyAdministrationDocument,
    "\n  mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {\n    administer(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n": typeof types.AdministerDocument,
    "\n  query AiRemaining {\n    aiRemaining {\n      function\n      remaining\n    }\n  }\n": typeof types.AiRemainingDocument,
    "\n  fragment AccidentChargeFields on AccidentCharge {\n    method\n    payer\n    copayment\n    amounts {\n      technical\n      medicine\n      examination\n      other\n      total\n    }\n  }\n": typeof types.AccidentChargeFieldsFragmentDoc,
    "\n  query AccidentFeeItemsOn($on: Date!) {\n    accidentFeeItems(on: $on) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n    }\n  }\n": typeof types.AccidentFeeItemsOnDocument,
    "\n  query AccountingSets($patientId: Long!, $on: Date!) {\n    orderSets(kind: \"会計\", patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        name\n        accountingScope\n      }\n      items {\n        displayName\n      }\n    }\n  }\n": typeof types.AccountingSetsDocument,
    "\n  query AccountingItemsOfSet($id: Long!, $on: Date!) {\n    accountingItemsOfSet(orderSetId: $id, on: $on) {\n      procedureCode\n      medicineCode\n      equipmentCode\n      nonInsuredServiceId\n      quantity\n    }\n  }\n": typeof types.AccountingItemsOfSetDocument,
    "\n  fragment ItemFields on CalculationItemView {\n    code\n    name\n    feeAmount\n    isExcluded\n    item {\n      id\n      quantity\n      commentMasterId\n      commentValue\n      medicalProcedureMasterId\n      bundledBy\n      ratePercent\n      specialCharge\n      origin\n      mealFeeId\n      accidentFeeItemId\n      statementColumn\n      isColumnManual\n    }\n  }\n": typeof types.ItemFieldsFragmentDoc,
    "\n  fragment UnitFields on CalculationUnitView {\n    insuranceName\n    isCommentOnly\n    orderId\n    totalPoints\n    unit {\n      id\n      categoryCode\n      claimType\n      insuranceCombinationId\n      departmentId\n      isAutoCalculated\n      accidentSite\n      points\n      feeAmount\n      times\n    }\n    items {\n      ...ItemFields\n    }\n  }\n": typeof types.UnitFieldsFragmentDoc,
    "\n  fragment ProblemFields on AccountingProblemReport {\n    id\n    severity\n    message\n    isDismissed\n    serviceDate\n    hintKey\n  }\n": typeof types.ProblemFieldsFragmentDoc,
    "\n  fragment InvoiceFields on InvoiceView {\n    amount\n    paidAmount\n    insurerPaidAmount\n    balance\n    balanceKind\n    invoice {\n      id\n      patientId\n      status\n      issuedOn\n      excludedFromCollection\n      sessionAccountingId\n      costCalendarId\n      accidentStatementId\n      overriddenAmount\n      overriddenMealAmount\n      discountAmount\n    }\n  }\n": typeof types.InvoiceFieldsFragmentDoc,
    "\n  fragment RevisionFields on AccountingRevisionView {\n    staffName\n    revision {\n      id\n      editedAt\n      trigger\n      pointDifference\n    }\n  }\n": typeof types.RevisionFieldsFragmentDoc,
    "\n  query BillingCombinations($patientId: Long!, $on: Date) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n      patientHealthInsuranceId\n      patientAccidentInsuranceId\n      patientTrafficAccidentId\n    }\n  }\n": typeof types.BillingCombinationsDocument,
    "\n  query InvoiceBatch($id: Long!) {\n    invoiceBatch(id: $id) {\n      succeeded\n      failed\n      remaining\n      batch {\n        id\n        kind\n        status\n      }\n      lines {\n        item {\n          id\n          result\n          errorMessage\n        }\n        patient {\n          name\n        }\n        yearMonth\n      }\n    }\n  }\n": typeof types.InvoiceBatchDocument,
    "\n  mutation StopInvoiceBatch($id: Long!) {\n    stopInvoiceBatch(id: $id) {\n      remaining\n    }\n  }\n": typeof types.StopInvoiceBatchDocument,
    "\n  query ConsentChoices($patientId: Long!, $on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      priceWithTax\n      selectiveKind\n      needsConsent\n    }\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        name\n      }\n      room {\n        name\n      }\n    }\n  }\n": typeof types.ConsentChoicesDocument,
    "\n  query UninsuredChargeCheck($input: UninsuredExplanationInput!) {\n    uninsuredChargeCheck(input: $input) {\n      service {\n        id\n        name\n      }\n      canCollect\n      reasons\n      explanation\n    }\n  }\n": typeof types.UninsuredChargeCheckDocument,
    "\n  mutation ExplainUninsuredCharges($input: UninsuredExplanationInput!) {\n    explainUninsuredCharges(input: $input) {\n      state\n    }\n  }\n": typeof types.ExplainUninsuredChargesDocument,
    "\n  query UninsuredConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      serviceName\n      roomName\n      explainedByName\n      state\n      consent {\n        id\n        amount\n        explainedAt\n        consentedOn\n        revokedOn\n        notCollectedReason\n      }\n    }\n  }\n": typeof types.UninsuredConsentsDocument,
    "\n  query UninsuredConsentForm($ids: [Long!]!) {\n    uninsuredConsentForm(ids: $ids)\n  }\n": typeof types.UninsuredConsentFormDocument,
    "\n  mutation RecordUninsuredConsent($ids: [Long!]!, $fileId: Long!, $consentedOn: Date) {\n    recordUninsuredConsent(ids: $ids, patientFileId: $fileId, consentedOn: $consentedOn) {\n      state\n    }\n  }\n": typeof types.RecordUninsuredConsentDocument,
    "\n  mutation DeclineUninsuredConsent($ids: [Long!]!, $reason: String!) {\n    declineUninsuredConsent(ids: $ids, reason: $reason) {\n      state\n    }\n  }\n": typeof types.DeclineUninsuredConsentDocument,
    "\n  mutation RevokeUninsuredConsent($id: Long!, $revokedOn: Date) {\n    revokeUninsuredConsent(id: $id, revokedOn: $revokedOn) {\n      state\n    }\n  }\n": typeof types.RevokeUninsuredConsentDocument,
    "\n  fragment DocumentHeader on DocumentHeader {\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    visitedOn\n    doctorName\n  }\n": typeof types.DocumentHeaderFragmentDoc,
    "\n  fragment PrivateLines on PrivateLine {\n    name\n    amount\n    taxAmount\n  }\n": typeof types.PrivateLinesFragmentDoc,
    "\n  fragment MedicineLines on MedicineDocument {\n    header {\n      ...DocumentHeader\n    }\n    medicines {\n      name\n      dose\n      usage\n      amount\n      comment\n    }\n  }\n": typeof types.MedicineLinesFragmentDoc,
    "\n  query OutpatientDocuments($sessionId: Long!, $kinds: [OutpatientDocumentKind!]) {\n    outpatientDocuments(sessionId: $sessionId, kinds: $kinds) {\n      receipt {\n        header {\n          ...DocumentHeader\n        }\n        issuedOn\n        charges {\n          insuranceName\n          points\n          burdenRate\n          amount\n          yenPerPoint\n          accident {\n            __typename\n          }\n        }\n        sections {\n          section\n          points\n        }\n        totalPoints\n        insuranceAmount\n        privateLines {\n          ...PrivateLines\n        }\n        discountAmount\n        totalAmount\n        paidAmount\n        balance\n        balanceKind\n        paidAt\n      }\n      statement {\n        header {\n          ...DocumentHeader\n        }\n        lines {\n          section\n          names\n          points\n          times\n        }\n        totalPoints\n        privateLines {\n          ...PrivateLines\n        }\n        insuranceAmount\n      }\n      prescriptions {\n        ...PrescriptionSheet\n      }\n      medicineInformation {\n        ...MedicineLines\n      }\n      medicineNotebook {\n        ...MedicineLines\n      }\n    }\n  }\n": typeof types.OutpatientDocumentsDocument,
    "\n  fragment InpatientDocument on InpatientInvoiceDocument {\n    invoiceId\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    departmentName\n    yearMonth\n    from\n    to\n    issuedOn\n    charges {\n      insuranceName\n      points\n      burdenRate\n      insuranceAmount\n      yenPerPoint\n      accident {\n        __typename\n      }\n    }\n    sections {\n      section\n      points\n    }\n    totalPoints\n    insuranceAmount\n    mealAmount\n    privateLines {\n      ...PrivateLines\n    }\n    discountAmount\n    totalAmount\n  }\n": typeof types.InpatientDocumentFragmentDoc,
    "\n  query InpatientReceipt($paymentId: Long!) {\n    inpatientReceipt(paymentId: $paymentId) {\n      invoice {\n        ...InpatientDocument\n      }\n      methodName\n      paidAt\n      receivedAmount\n      paidAmount\n      balance\n      balanceKind\n    }\n  }\n": typeof types.InpatientReceiptDocument,
    "\n  query AccidentReceipt($paymentId: Long!) {\n    accidentInvoiceReceipt(paymentId: $paymentId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      issuedOn\n      periodStart\n      periodEnd\n      lines {\n        name\n        amount\n      }\n      discountAmount\n      totalAmount\n      receivedAmount\n      methodName\n      paidAt\n      balance\n      balanceKind\n    }\n  }\n": typeof types.AccidentReceiptDocument,
    "\n  query SettlementReceipt($id: Long!) {\n    settlementReceipt(id: $id) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      methodName\n      settlement {\n        totalAmount\n        settledAt\n        periodFrom\n        periodTo\n      }\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          amount\n        }\n      }\n    }\n  }\n": typeof types.SettlementReceiptDocument,
    "\n  query ExportInvoiceBalances($scope: CollectionScope!, $from: Date!, $to: Date!) {\n    exportInvoiceBalances(scope: $scope, from: $from, to: $to)\n  }\n": typeof types.ExportInvoiceBalancesDocument,
    "\n  query InpatientCollections($yearMonth: String!) {\n    inpatientCollections(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n        hospitalizationId\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.InpatientCollectionsDocument,
    "\n  mutation StartPaymentBatch($invoiceIds: [Long!]!, $paymentMethodId: Long) {\n    startInpatientPaymentBatch(invoiceIds: $invoiceIds, paymentMethodId: $paymentMethodId) {\n      batch {\n        id\n      }\n    }\n  }\n": typeof types.StartPaymentBatchDocument,
    "\n  query PendingMachinePayments {\n    pendingMachinePayments {\n      sentAmount\n      sentAt\n      paidAmount\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.PendingMachinePaymentsDocument,
    "\n  mutation HandleOrderCost($accountingId: Long!, $orderId: Long!, $resolution: CostSyncConflictResolution!) {\n    handleOrderCost(sessionAccountingId: $accountingId, orderId: $orderId, resolution: $resolution) {\n      canConfirm\n    }\n  }\n": typeof types.HandleOrderCostDocument,
    "\n  query OutpatientBillings($from: Date!, $to: Date!) {\n    outpatientBillings(from: $from, to: $to) {\n      state\n      redProblems\n      accounting {\n        id\n      }\n      session {\n        id\n        scheduledAt\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.OutpatientBillingsDocument,
    "\n  query InvoiceSessions($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      invoice {\n        invoice {\n          id\n        }\n      }\n      session {\n        id\n        scheduledAt\n      }\n    }\n  }\n": typeof types.InvoiceSessionsDocument,
    "\n  query SessionAccounting($sessionId: Long!) {\n    sessionAccounting(sessionId: $sessionId) {\n      canConfirm\n      totalPoints\n      insuranceAmount\n      privateAmount\n      patientAmount\n      accounting {\n        id\n        status\n        visitKind\n      }\n      session {\n        id\n        status\n        scheduledAt\n        doctorId\n        patientId\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        points\n        amount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      specialCharges {\n        kind\n        medicineNames\n        total\n      }\n      units {\n        ...UnitFields\n      }\n      unimportedOrders {\n        orderId\n        kind\n        reason\n        isOtherDepartment\n      }\n      conflicts {\n        orderId\n        kind\n        isCanceled\n        conflict {\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n    outpatientRecord(sessionId: $sessionId) {\n      record {\n        id\n        content\n      }\n    }\n  }\n": typeof types.SessionAccountingDocument,
    "\n  query AccountingRevisions($accountingId: Long!) {\n    accountingRevisions(sessionAccountingId: $accountingId) {\n      ...RevisionFields\n    }\n  }\n": typeof types.AccountingRevisionsDocument,
    "\n  mutation OpenSessionAccounting($sessionId: Long!) {\n    openSessionAccounting(sessionId: $sessionId) {\n      canConfirm\n    }\n  }\n": typeof types.OpenSessionAccountingDocument,
    "\n  mutation AddCalculationUnit($accountingId: Long!, $input: CalculationUnitInput!) {\n    addCalculationUnit(sessionAccountingId: $accountingId, input: $input) {\n      canConfirm\n    }\n  }\n": typeof types.AddCalculationUnitDocument,
    "\n  mutation UpdateCalculationUnit($id: Long!, $input: CalculationUnitChangeInput!) {\n    updateCalculationUnit(calculationUnitId: $id, input: $input) {\n      canConfirm\n    }\n  }\n": typeof types.UpdateCalculationUnitDocument,
    "\n  mutation UpdateCalculationItem($id: Long!, $quantity: Decimal, $commentValue: String, $removesRate: Boolean) {\n    updateCalculationItem(\n      calculationItemId: $id\n      quantity: $quantity\n      commentValue: $commentValue\n      removesRate: $removesRate\n    ) {\n      canConfirm\n    }\n  }\n": typeof types.UpdateCalculationItemDocument,
    "\n  mutation RemoveCalculationItems($ids: [Long!]!) {\n    removeCalculationItems(calculationItemIds: $ids) {\n      canConfirm\n    }\n  }\n": typeof types.RemoveCalculationItemsDocument,
    "\n  mutation ChangeVisitKind($accountingId: Long!, $visitKind: SessionAccountingVisitKind!) {\n    changeVisitKind(sessionAccountingId: $accountingId, visitKind: $visitKind) {\n      canConfirm\n    }\n  }\n": typeof types.ChangeVisitKindDocument,
    "\n  mutation ReimportSessionAccounting($accountingId: Long!) {\n    reimportSessionAccounting(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n": typeof types.ReimportSessionAccountingDocument,
    "\n  mutation ConfirmSessionAccounting($accountingId: Long!, $overriddenAmount: Decimal, $usesCalculatedAmount: Boolean) {\n    confirmSessionAccounting(\n      sessionAccountingId: $accountingId\n      overriddenAmount: $overriddenAmount\n      usesCalculatedAmount: $usesCalculatedAmount\n    ) {\n      difference\n      sessionAccounting {\n        invoice {\n          invoice {\n            id\n          }\n        }\n      }\n    }\n  }\n": typeof types.ConfirmSessionAccountingDocument,
    "\n  mutation CancelAccountingConfirmation($accountingId: Long!) {\n    cancelAccountingConfirmation(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n": typeof types.CancelAccountingConfirmationDocument,
    "\n  query BillingVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientAccountings(patientId: $patientId, after: $after) {\n      hasMore\n      accountings {\n        session {\n          id\n          scheduledAt\n          status\n          visitPurposeId\n        }\n        totalPoints\n        accounting {\n          status\n        }\n        invoice {\n          ...InvoiceFields\n        }\n      }\n    }\n  }\n": typeof types.BillingVisitsDocument,
    "\n  query BillingStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n      }\n    }\n  }\n": typeof types.BillingStaysDocument,
    "\n  query StayMonths($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n  }\n": typeof types.StayMonthsDocument,
    "\n  query PatientInvoices($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      calendar {\n        id\n      }\n      accidentStatement {\n        id\n        periodStart\n        periodEnd\n        scope\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.PatientInvoicesDocument,
    "\n  query InvoicePayments($invoiceId: Long!) {\n    invoicePayments(invoiceId: $invoiceId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      invoice {\n        ...InvoiceFields\n        specialCharges {\n          id\n          kind\n          amount\n          taxAmount\n        }\n      }\n      insuranceAmount\n      mealAmount\n      privateAmount\n      allocation {\n        insuranceUnpaid\n        privateUnpaid\n      }\n      payments {\n        methodName\n        receiverName\n        isCanceled\n        payment {\n          id\n          amount\n          paidAt\n          paymentMethodId\n          batchSettlementId\n          canceledPaymentId\n          receivedBy\n        }\n      }\n      pastUnpaid\n      pastOverpaid\n      defaultPaymentMethodId\n    }\n  }\n": typeof types.InvoicePaymentsDocument,
    "\n  mutation RegisterPayment($invoiceId: Long!, $input: PaymentInput!) {\n    registerPayment(invoiceId: $invoiceId, input: $input) {\n      pastUnpaid\n    }\n  }\n": typeof types.RegisterPaymentDocument,
    "\n  mutation UpdatePayment($id: Long!, $input: PaymentInput!) {\n    updatePayment(paymentId: $id, input: $input) {\n      pastUnpaid\n    }\n  }\n": typeof types.UpdatePaymentDocument,
    "\n  mutation CancelPayment($id: Long!) {\n    cancelPayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n": typeof types.CancelPaymentDocument,
    "\n  mutation DeletePayment($id: Long!) {\n    deletePayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n": typeof types.DeletePaymentDocument,
    "\n  mutation SetInvoiceDiscount($invoiceId: Long!, $amount: Decimal!) {\n    setInvoiceDiscount(invoiceId: $invoiceId, amount: $amount) {\n      pastUnpaid\n    }\n  }\n": typeof types.SetInvoiceDiscountDocument,
    "\n  mutation SendToPaymentMachine($invoiceId: Long!) {\n    sendToPaymentMachine(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n": typeof types.SendToPaymentMachineDocument,
    "\n  mutation PayAtSimulatedMachine($invoiceId: Long!) {\n    payAtSimulatedMachine(invoiceId: $invoiceId)\n  }\n": typeof types.PayAtSimulatedMachineDocument,
    "\n  mutation ReceivePaymentMachineResult($invoiceId: Long!) {\n    receivePaymentMachineResult(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n": typeof types.ReceivePaymentMachineResultDocument,
    "\n  mutation SetInvoiceExcluded($invoiceId: Long!, $isExcluded: Boolean!) {\n    setInvoiceExcludedFromCollection(invoiceId: $invoiceId, isExcluded: $isExcluded) {\n      pastUnpaid\n    }\n  }\n": typeof types.SetInvoiceExcludedDocument,
    "\n  query PaymentMethods {\n    paymentMethods {\n      id\n      name\n    }\n  }\n": typeof types.PaymentMethodsDocument,
    "\n  mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {\n    dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {\n      id\n    }\n  }\n": typeof types.DismissProblemDocument,
    "\n  query BatchSettlements($patientId: Long!) {\n    batchSettlements(patientId: $patientId) {\n      id\n      periodFrom\n      periodTo\n      settledAt\n      canceledAt\n      totalAmount\n    }\n  }\n": typeof types.BatchSettlementsDocument,
    "\n  query SettlementCandidates($patientId: Long!, $from: Date!, $to: Date!) {\n    settlementCandidates(patientId: $patientId, from: $from, to: $to) {\n      totalAmount\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          balance\n        }\n      }\n      excluded {\n        sessionId\n        visitedOn\n        amount\n        reason\n      }\n    }\n  }\n": typeof types.SettlementCandidatesDocument,
    "\n  mutation SettleInvoices($patientId: Long!, $from: Date!, $to: Date!, $methodId: Long!, $total: Decimal!) {\n    settleInvoices(patientId: $patientId, from: $from, to: $to, paymentMethodId: $methodId, confirmedTotal: $total) {\n      settlement {\n        id\n      }\n    }\n  }\n": typeof types.SettleInvoicesDocument,
    "\n  mutation CancelBatchSettlement($id: Long!) {\n    cancelBatchSettlement(id: $id) {\n      id\n    }\n  }\n": typeof types.CancelBatchSettlementDocument,
    "\n  query TravelInsuranceStatement($sessionId: Long!) {\n    travelInsuranceStatement(sessionId: $sessionId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      romanName\n      officialName\n      birthDate\n      visitedOn\n      issuedOn\n      lines {\n        section\n        sectionInEnglish\n        amount\n      }\n      diseaseNames\n      totalAmount\n      paidAmount\n    }\n  }\n": typeof types.TravelInsuranceStatementDocument,
    "\n  mutation SaveTravelInsuranceStatement($sessionId: Long!) {\n    saveTravelInsuranceStatement(sessionId: $sessionId) {\n      id\n    }\n  }\n": typeof types.SaveTravelInsuranceStatementDocument,
    "\n  mutation ChangeStatementColumn($itemId: Long!, $column: StatementColumn) {\n    changeStatementColumn(calculationItemId: $itemId, column: $column)\n  }\n": typeof types.ChangeStatementColumnDocument,
    "\n  query PatientCalendar($patientId: Long!, $from: Date!, $to: Date!) {\n    patientCalendar(patientId: $patientId, from: $from, to: $to) {\n      undatedOrderCount\n      days {\n        date\n        dayNumber\n      }\n      rows {\n        doctorName\n        startDate\n        endDate\n        isOpenEnded\n        order {\n          id\n          kind\n          status\n          startDate\n          endDate\n          note\n        }\n        rp {\n          ...RpFields\n        }\n        content {\n          ...OrderContentFields\n        }\n        doses {\n          status\n          performerName\n          task {\n            ...TaskFields\n          }\n          record {\n            ...AdministrationFields\n          }\n        }\n      }\n      receptions {\n        orderId\n        reception {\n          id\n          performedAt\n        }\n      }\n      rehabilitations {\n        record {\n          id\n          orderId\n          startedAt\n          isDeleted\n        }\n      }\n      documents {\n        typeName\n        authorName\n        document {\n          id\n          performedAt\n          content\n        }\n      }\n      measurements {\n        categoryName\n        item {\n          id\n          name\n          unit\n          inputType\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        values {\n          measurementRecordId\n          recordedAt\n          recordedByName\n          value\n          abnormalFlag\n          memo\n        }\n      }\n      labTestResults {\n        name\n        rows {\n          labTest {\n            id\n            name\n            unit\n          }\n          cells {\n            orderId\n            testedOn\n            result {\n              value\n              abnormalFlag\n            }\n          }\n        }\n      }\n      latestBefore {\n        subject\n        name\n        date\n      }\n    }\n  }\n": typeof types.PatientCalendarDocument,
    "\n  query AccidentInsuranceMonths($patientId: Long!) {\n    accidentInsuranceMonths(patientId: $patientId) {\n      insurance {\n        id\n        injuredOn\n      }\n      months {\n        id\n        yearMonth\n        scope\n        outcome\n        newOrContinued\n        periodStart\n        periodEnd\n        actualDays\n        claimCount\n      }\n    }\n  }\n": typeof types.AccidentInsuranceMonthsDocument,
    "\n  query SuggestAccidentMonth($id: Long!, $scope: AccidentInsuranceMonthScope, $yearMonth: String!) {\n    suggestAccidentInsuranceMonth(accidentInsuranceId: $id, scope: $scope, yearMonth: $yearMonth) {\n      outcome\n      newOrContinued\n      periodStart\n      periodEnd\n      claimCount\n    }\n  }\n": typeof types.SuggestAccidentMonthDocument,
    "\n  mutation SaveAccidentMonth($id: Long!, $input: AccidentMonthInput!) {\n    saveAccidentInsuranceMonth(accidentInsuranceId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveAccidentMonthDocument,
    "\n  mutation DecideAdjustment($id: Long!, $decision: ReviewAdjustmentDecision!, $reason: String) {\n    decideReviewAdjustment(id: $id, decision: $decision, reason: $reason) {\n      isProcessed\n    }\n  }\n": typeof types.DecideAdjustmentDocument,
    "\n  mutation ConfirmReviewedInsurer($id: Long!, $input: InsurerConfirmationInput) {\n    confirmReviewedInsurer(id: $id, input: $input) {\n      isProcessed\n    }\n  }\n": typeof types.ConfirmReviewedInsurerDocument,
    "\n  query ReviewMatchCandidates($id: Long!) {\n    reviewMatchCandidates(adjustmentId: $id) {\n      insuranceName\n      patient {\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        totalPoints\n      }\n    }\n  }\n": typeof types.ReviewMatchCandidatesDocument,
    "\n  mutation MatchReviewAdjustment($id: Long!, $receiptId: Long!) {\n    matchReviewAdjustment(id: $id, receiptId: $receiptId) {\n      isProcessed\n    }\n  }\n": typeof types.MatchReviewAdjustmentDocument,
    "\n  fragment ClaimFileFields on ClaimFileView {\n    deadline\n    file {\n      id\n      payer\n      purpose\n      scope\n      status\n      fileName\n      storageKey\n      laborOffice\n      receiptCount\n      totalPoints\n      generatedAt\n      submittedAt\n      resultMessage\n      returnFileId\n    }\n    problems {\n      isExcluded\n      patient {\n        id\n        patientNumber\n        name\n      }\n      error {\n        id\n        kind\n        message\n      }\n    }\n  }\n": typeof types.ClaimFileFieldsFragmentDoc,
    "\n  query ClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      ...ClaimFileFields\n    }\n  }\n": typeof types.ClaimFilesDocument,
    "\n  query MonthReceipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        patient {\n          id\n        }\n        receipt {\n          id\n          status\n        }\n      }\n    }\n  }\n": typeof types.MonthReceiptsDocument,
    "\n  mutation StartClaimFile(\n    $claimMonth: String!\n    $payer: UkeFilePayer!\n    $purpose: UkeFilePurpose!\n    $scope: UkeFileScope\n  ) {\n    startClaimFile(claimMonth: $claimMonth, payer: $payer, purpose: $purpose, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n": typeof types.StartClaimFileDocument,
    "\n  mutation StartAccidentClaimFiles($claimMonth: String!, $scope: UkeFileScope) {\n    startAccidentClaimFiles(claimMonth: $claimMonth, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n": typeof types.StartAccidentClaimFilesDocument,
    "\n  mutation SubmitClaimFile($id: Long!) {\n    submitClaimFile(id: $id) {\n      deadline\n    }\n  }\n": typeof types.SubmitClaimFileDocument,
    "\n  mutation ConfirmClaimFile($id: Long!) {\n    confirmClaimFile(id: $id) {\n      deadline\n    }\n  }\n": typeof types.ConfirmClaimFileDocument,
    "\n  query Receipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        ...ReceiptFields\n      }\n      otherProblems {\n        patient {\n          id\n          name\n        }\n        problem {\n          ...ReceiptProblemFields\n        }\n      }\n    }\n    heldReceipts {\n      ...ReceiptFields\n    }\n  }\n": typeof types.ReceiptsDocument,
    "\n  mutation OpenReceipts($claimMonth: String!) {\n    openReceipts(claimMonth: $claimMonth) {\n      claimMonth\n    }\n  }\n": typeof types.OpenReceiptsDocument,
    "\n  mutation ReleaseReceipt($id: Long!, $claimMonth: String!, $insuranceConfirmed: Boolean) {\n    releaseReceipt(id: $id, claimMonth: $claimMonth, insuranceConfirmed: $insuranceConfirmed) {\n      claimMonth\n    }\n  }\n": typeof types.ReleaseReceiptDocument,
    "\n  query SpecialNoteCodes {\n    specialNoteCodes {\n      label\n    }\n  }\n": typeof types.SpecialNoteCodesDocument,
    "\n  mutation RegisterReceiptRemark($patientId: Long!, $input: ReceiptRemarkInput!) {\n    registerReceiptRemark(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterReceiptRemarkDocument,
    "\n  mutation UpdateReceiptRemark($id: Long!, $input: ReceiptRemarkInput!) {\n    updateReceiptRemark(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateReceiptRemarkDocument,
    "\n  mutation RegisterSymptomDescriptions($patientId: Long!, $input: SymptomDescriptionInput!) {\n    registerSymptomDescriptions(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterSymptomDescriptionsDocument,
    "\n  mutation UpdateSymptomDescriptions($id: Long!, $input: SymptomDescriptionInput!) {\n    updateSymptomDescriptions(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateSymptomDescriptionsDocument,
    "\n  mutation RegisterSpecialNote($patientId: Long!, $input: SpecialNoteInput!) {\n    registerSpecialNote(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterSpecialNoteDocument,
    "\n  mutation UpdateSpecialNote($id: Long!, $input: SpecialNoteInput!) {\n    updateSpecialNote(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateSpecialNoteDocument,
    "\n  fragment AdjustmentFields on ReviewAdjustmentView {\n    doctorName\n    adjustment {\n      id\n      decision\n      itemName\n      pointDifference\n      reason\n      reasonCode\n      receiptId\n    }\n    insurer {\n      currentInsurerNumber\n      insurerNumber\n      symbol\n      number\n      validFrom\n      isConfirmed\n    }\n    request {\n      ...RequestFields\n    }\n  }\n": typeof types.AdjustmentFieldsFragmentDoc,
    "\n  fragment NoticeFields on ReviewNoticeView {\n    isProcessed\n    notice {\n      id\n      kind\n      claimMonth\n      payer\n      receivedAt\n      paidAmount\n    }\n    receipts {\n      patientName\n      patientNumber\n      treatmentMonth\n      scope\n      claimedPoints\n      receivablePoints\n      receivableAmount\n      patient {\n        id\n      }\n      receipt {\n        id\n      }\n      adjustments {\n        ...AdjustmentFields\n      }\n    }\n  }\n": typeof types.NoticeFieldsFragmentDoc,
    "\n  query ReviewNotices($from: String!, $to: String!) {\n    reviewNotices(from: $from, to: $to) {\n      ...NoticeFields\n    }\n  }\n": typeof types.ReviewNoticesDocument,
    "\n  query AvailableReviewNotices {\n    availableReviewNotices {\n      id\n      fileName\n      kind\n      payer\n      claimMonth\n    }\n  }\n": typeof types.AvailableReviewNoticesDocument,
    "\n  mutation DownloadReviewNotice($id: Long!) {\n    downloadReviewNotice(id: $id) {\n      storageKey\n    }\n  }\n": typeof types.DownloadReviewNoticeDocument,
    "\n  mutation ImportReviewNotice($storageKey: String!) {\n    importReviewNotice(storageKey: $storageKey) {\n      isProcessed\n    }\n  }\n": typeof types.ImportReviewNoticeDocument,
    "\n  fragment RequestFields on ReassessmentRequest {\n    id\n    kind\n    status\n    reason\n    result\n    submittedOn\n  }\n": typeof types.RequestFieldsFragmentDoc,
    "\n  mutation SubmitReassessment($requestId: Long!) {\n    submitReassessment(requestId: $requestId) {\n      request {\n        id\n      }\n    }\n  }\n": typeof types.SubmitReassessmentDocument,
    "\n  mutation RecordReassessment($requestId: Long!, $result: ReassessmentRequestResult!) {\n    recordReassessmentResult(requestId: $requestId, result: $result) {\n      id\n    }\n  }\n": typeof types.RecordReassessmentDocument,
    "\n  query ReassessmentDocument($requestId: Long!) {\n    reassessmentDocument(requestId: $requestId) {\n      claimMonth\n      insurerNumber\n      itemName\n      payer\n      pointDifference\n      reviewReason\n      institution {\n        name\n        institutionCode\n        address\n        phoneNumber\n      }\n      patient {\n        name\n        patientNumber\n      }\n      receipt {\n        treatmentMonth\n        scope\n        totalPoints\n      }\n      request {\n        kind\n        reason\n        submittedOn\n      }\n    }\n  }\n": typeof types.ReassessmentDocumentDocument,
    "\n  query ReceiptPreview($id: Long!, $patientId: Long!, $purpose: UkeFilePurpose!) {\n    receiptPreview(id: $id, purpose: $purpose) {\n      canBeClaimed\n      problems {\n        ...ReceiptProblemFields\n      }\n      outsidePrescriptions {\n        orderId\n        issuedOn\n        rps {\n          rp {\n            id\n          }\n          items {\n            name\n          }\n        }\n      }\n      content {\n        patientName\n        totalPoints\n        dpcPoints\n        burdenRate\n        specialNotes\n        institution {\n          name\n          institutionCode\n        }\n        patient {\n          birthDate\n          sex\n        }\n        insurance {\n          insurerNumber\n          symbol\n          number\n          relationship\n        }\n        subsidies {\n          subsidy {\n            id\n            payerNumber\n            recipientNumber\n          }\n          system {\n            name\n          }\n        }\n        diseases {\n          disease {\n            id\n            displayName\n            isMain\n            startDate\n            outcome\n          }\n        }\n        lines {\n          categoryCode\n          points\n          times\n          items {\n            code\n            name\n            quantity\n            isComment\n            isCombined\n            commentValue\n          }\n        }\n        meals {\n          name\n          count\n          amount\n        }\n        remarks {\n          id\n          text\n          commentMasterId\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n          orderId\n          hospitalizationId\n        }\n        symptomDescriptions {\n          id\n          category\n          text\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n        }\n      }\n    }\n    receiptSpecialNotes(patientId: $patientId) {\n      id\n      code\n      startDate\n      endDate\n    }\n  }\n": typeof types.ReceiptPreviewDocument,
    "\n  mutation RemoveReceiptRemark($id: Long!) {\n    removeReceiptRemark(id: $id)\n  }\n": typeof types.RemoveReceiptRemarkDocument,
    "\n  mutation RemoveSymptomDescriptions($id: Long!) {\n    removeSymptomDescriptions(id: $id)\n  }\n": typeof types.RemoveSymptomDescriptionsDocument,
    "\n  mutation RemoveSpecialNote($id: Long!) {\n    removeSpecialNote(id: $id)\n  }\n": typeof types.RemoveSpecialNoteDocument,
    "\n  fragment ReceiptProblemFields on ReceiptProblem {\n    kind\n    message\n    blocksClaim\n  }\n": typeof types.ReceiptProblemFieldsFragmentDoc,
    "\n  fragment ReceiptFields on ReceiptView {\n    claimMonth\n    insuranceName\n    payer\n    specialNotes\n    patient {\n      id\n      patientNumber\n      name\n      kana\n    }\n    problems {\n      ...ReceiptProblemFields\n    }\n    receipt {\n      id\n      scope\n      status\n      treatmentMonth\n      periodStart\n      periodEnd\n      actualDays\n      totalPoints\n      insuranceCombinationId\n    }\n  }\n": typeof types.ReceiptFieldsFragmentDoc,
    "\n  mutation HoldReceipt($id: Long!) {\n    holdReceipt(id: $id) {\n      claimMonth\n    }\n  }\n": typeof types.HoldReceiptDocument,
    "\n  query ReturnFiles($from: String!, $to: String!) {\n    returnFiles(from: $from, to: $to) {\n      notice\n      file {\n        id\n        kind\n        payer\n        processedMonth\n        uploadedAt\n        submittedAt\n      }\n      receipts {\n        receiptNumber\n        patientName\n        scope\n        state\n        treatmentMonth\n        patient {\n          id\n          patientNumber\n        }\n        receipt {\n          id\n          status\n        }\n        reasons {\n          id\n          code\n          reason\n          isFixed\n        }\n      }\n    }\n  }\n": typeof types.ReturnFilesDocument,
    "\n  query AvailableReturnFiles {\n    availableReturnFiles {\n      id\n      fileName\n      kind\n      payer\n      processedOn\n      downloadableUntil\n    }\n  }\n": typeof types.AvailableReturnFilesDocument,
    "\n  mutation DownloadReturnFile($id: Long!) {\n    downloadReturnFile(id: $id) {\n      storageKey\n    }\n  }\n": typeof types.DownloadReturnFileDocument,
    "\n  mutation ImportReturnFile($storageKey: String!) {\n    importReturnFile(storageKey: $storageKey) {\n      file {\n        id\n      }\n    }\n  }\n": typeof types.ImportReturnFileDocument,
    "\n  mutation MarkReturnReason($id: Long!, $isFixed: Boolean!) {\n    markReturnReason(id: $id, isFixed: $isFixed) {\n      notice\n    }\n  }\n": typeof types.MarkReturnReasonDocument,
    "\n  mutation CreateReclaimFile($id: Long!, $claimMonth: String!) {\n    createReclaimFile(returnFileId: $id, claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n      }\n    }\n  }\n": typeof types.CreateReclaimFileDocument,
    "\n  fragment StatisticFields on ReviewStatistic {\n    code\n    name\n    count\n    reducedPoints\n  }\n": typeof types.StatisticFieldsFragmentDoc,
    "\n  query ReviewStatistics($from: String!, $to: String!) {\n    reviewStatistics(from: $from, to: $to) {\n      totalCount\n      totalReducedPoints\n      byItem {\n        ...StatisticFields\n      }\n      byReason {\n        ...StatisticFields\n      }\n      byDoctor {\n        ...StatisticFields\n      }\n    }\n  }\n": typeof types.ReviewStatisticsDocument,
    "\n  query ClaimWithdrawals($statuses: [ReassessmentRequestStatus!], $month: String) {\n    claimWithdrawals(statuses: $statuses, treatmentMonth: $month) {\n      claimMonth\n      payer\n      patient {\n        id\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        treatmentMonth\n        scope\n      }\n      request {\n        ...RequestFields\n      }\n    }\n  }\n": typeof types.ClaimWithdrawalsDocument,
    "\n  mutation CreateClaimWithdrawal($receiptId: Long!, $reason: String!) {\n    createClaimWithdrawal(receiptId: $receiptId, reason: $reason) {\n      id\n    }\n  }\n": typeof types.CreateClaimWithdrawalDocument,
    "\n  mutation FinishConsultation($sessionId: Long!) {\n    finishConsultation(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n": typeof types.FinishConsultationDocument,
    "\n  query OlderRecords($sessionId: Long!, $before: DateTime!) {\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n": typeof types.OlderRecordsDocument,
    "\n  mutation QuoteRecord($sessionId: Long!, $documentId: Long!) {\n    quoteRecord(sessionId: $sessionId, clinicalDocumentId: $documentId) {\n      id\n    }\n  }\n": typeof types.QuoteRecordDocument,
    "\n  mutation CopyOrder($orderId: Long!, $header: OrderHeaderInput!) {\n    copyOrder(orderId: $orderId, header: $header) {\n      doctorName\n    }\n  }\n": typeof types.CopyOrderDocument,
    "\n  query SinceLast($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          testedOn\n          result {\n            value\n            abnormalFlag\n          }\n        }\n      }\n    }\n    measurementCategories {\n      items {\n        item {\n          id\n          name\n          unit\n        }\n      }\n    }\n    measurements(patientId: $patientId, from: $from, to: $to) {\n      record {\n        recordedAt\n      }\n      values {\n        measurementItemId\n        value\n        abnormalFlag\n      }\n    }\n  }\n": typeof types.SinceLastDocument,
    "\n  query RecordTemplates {\n    recordTemplates {\n      id\n      name\n      content\n    }\n  }\n": typeof types.RecordTemplatesDocument,
    "\n  mutation InsertRecordTemplate($sessionId: Long!, $id: Long!) {\n    insertRecordTemplate(sessionId: $sessionId, recordTemplateId: $id) {\n      id\n    }\n  }\n": typeof types.InsertRecordTemplateDocument,
    "\n  fragment RecordDocument on ClinicalDocument {\n    id\n    content\n    status\n    patientId\n    authorId\n    performedAt\n    sessionId\n  }\n": typeof types.RecordDocumentFragmentDoc,
    "\n  query OutpatientRecord($sessionId: Long!) {\n    outpatientRecord(sessionId: $sessionId) {\n      session {\n        id\n        status\n        patientId\n        doctorId\n        scheduledAt\n        patientMemo\n        visitPurposeId\n      }\n      record {\n        ...RecordDocument\n      }\n      pastRecords {\n        ...RecordDocument\n      }\n      editorName\n      isEditable\n      aiConfirmedBy\n    }\n  }\n": typeof types.OutpatientRecordDocument,
    "\n  query OpenConfirmations {\n    confirmationRequests {\n      id\n      patientId\n      clinicalDocumentId\n      patientDiseaseId\n      requestedBy\n    }\n  }\n": typeof types.OpenConfirmationsDocument,
    "\n  mutation OpenOutpatientRecord($sessionId: Long!) {\n    openOutpatientRecord(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n": typeof types.OpenOutpatientRecordDocument,
    "\n  mutation CloseOutpatientRecord($sessionId: Long!) {\n    closeOutpatientRecord(sessionId: $sessionId)\n  }\n": typeof types.CloseOutpatientRecordDocument,
    "\n  mutation KeepOutpatientRecordOpen($sessionId: Long!) {\n    keepOutpatientRecordOpen(sessionId: $sessionId)\n  }\n": typeof types.KeepOutpatientRecordOpenDocument,
    "\n  mutation SaveOutpatientRecord($sessionId: Long!, $input: RecordInput!) {\n    saveOutpatientRecord(sessionId: $sessionId, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveOutpatientRecordDocument,
    "\n  query SearchDiseases($keyword: String!) {\n    searchDiseases(keyword: $keyword) {\n      code\n      name\n      icd10Code\n    }\n  }\n": typeof types.SearchDiseasesDocument,
    "\n  query ComposeDisease($code: String!, $modifiers: [DiseaseModifierInput!], $isSuspected: Boolean) {\n    composeDisease(diseaseCode: $code, modifiers: $modifiers, isSuspected: $isSuspected) {\n      displayName\n      icd10Code\n    }\n  }\n": typeof types.ComposeDiseaseDocument,
    "\n  mutation RegisterDisease($patientId: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    registerPatientDisease(patientId: $patientId, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n": typeof types.RegisterDiseaseDocument,
    "\n  mutation UpdateDisease($id: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    updatePatientDisease(id: $id, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n": typeof types.UpdateDiseaseDocument,
    "\n  query PatientDiseases($patientId: Long!) {\n    patientDiseases(patientId: $patientId) {\n      disease {\n        id\n        displayName\n        isMain\n        isSuspected\n        scope\n        startDate\n        endDate\n        outcome\n        status\n        dpcRole\n        insuranceCombinationId\n        showsOnReceipt\n        isForStatistics\n        isWorkRelated\n        managementFee\n        patientTrafficAccidentId\n      }\n      master {\n        code\n        name\n        icd10Code\n      }\n      modifiers {\n        modifierCode\n        name\n        position\n      }\n    }\n  }\n": typeof types.PatientDiseasesDocument,
    "\n  query InsuranceCombinations($patientId: Long!, $on: Date!) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n    }\n  }\n": typeof types.InsuranceCombinationsDocument,
    "\n  mutation UpdateDiseaseOutcomes($ids: [Long!]!, $outcome: PatientDiseaseOutcome!, $endDate: Date!, $doctorId: Long) {\n    updateDiseaseOutcomes(ids: $ids, outcome: $outcome, endDate: $endDate, doctorId: $doctorId) {\n      disease {\n        id\n      }\n    }\n  }\n": typeof types.UpdateDiseaseOutcomesDocument,
    "\n  query CostEstimatePreview($sessionId: Long, $hospitalizationId: Long, $through: Date) {\n    previewCostEstimate(sessionId: $sessionId, hospitalizationId: $hospitalizationId, through: $through) {\n      hasJapaneseInsurance\n      insuranceName\n      yenPerPoint\n      points\n      calculatedAmount\n      burdenLimit\n      contents\n      problems\n    }\n  }\n": typeof types.CostEstimatePreviewDocument,
    "\n  query CostEstimates($patientId: Long!) {\n    costEstimates(patientId: $patientId) {\n      estimate {\n        id\n        sessionId\n        hospitalizationId\n        lowAmount\n        highAmount\n        presentedBy\n        presentedAt\n        answer\n      }\n      currentAmount\n      isNearLimit\n    }\n  }\n": typeof types.CostEstimatesDocument,
    "\n  mutation SaveCostEstimate($input: CostEstimateInput!) {\n    saveCostEstimate(input: $input) {\n      isNearLimit\n    }\n  }\n": typeof types.SaveCostEstimateDocument,
    "\n  query SelfPayStandards {\n    selfPayStandards {\n      id\n      yenPerPoint\n      validFrom\n      validTo\n    }\n  }\n": typeof types.SelfPayStandardsDocument,
    "\n  mutation SaveSelfPayStandard($id: Long, $input: SelfPayStandardInput!) {\n    saveSelfPayStandard(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveSelfPayStandardDocument,
    "\n  mutation DeleteSelfPayStandard($id: Long!) {\n    deleteSelfPayStandard(id: $id)\n  }\n": typeof types.DeleteSelfPayStandardDocument,
    "\n  mutation SaveExplanation($id: Long!, $input: ExplanationAnswerInput!) {\n    saveExplanation(id: $id, input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n": typeof types.SaveExplanationDocument,
    "\n  mutation DiscardExplanation($id: Long!) {\n    discardExplanation(id: $id)\n  }\n": typeof types.DiscardExplanationDocument,
    "\n  mutation ConfirmExplanation($id: Long!) {\n    confirmExplanation(id: $id) {\n      ...ExplanationRecordFields\n    }\n  }\n": typeof types.ConfirmExplanationDocument,
    "\n  mutation CorrectExplanation($id: Long!, $reason: String!) {\n    correctExplanation(id: $id, reason: $reason) {\n      ...ExplanationRecordFields\n    }\n  }\n": typeof types.CorrectExplanationDocument,
    "\n  mutation StartExplanation($input: ExplanationStartInput!) {\n    startExplanation(input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n": typeof types.StartExplanationDocument,
    "\n  fragment ExplanationFormFields on ExplanationFormView {\n    form {\n      id\n      name\n      version\n      isImportant\n      questions\n      registeredBy\n      approvedBy\n      validFrom\n      validTo\n    }\n    texts {\n      id\n      language\n      content\n      origin\n      backTranslation\n      status\n    }\n    state\n    usedCount\n    problems\n  }\n": typeof types.ExplanationFormFieldsFragmentDoc,
    "\n  fragment ExplanationRecordFields on ExplanationRecordView {\n    record {\n      id\n      patientId\n      sessionId\n      hospitalizationId\n      explanationFormId\n      explainedBy\n      listener\n      language\n      interpretation\n      interpreterName\n      interpretationReason\n      shownJapanese\n      shownTranslation\n      addedText\n      patientWords\n      understanding\n      decision\n      decisionReason\n      signatureFileId\n      startedAt\n      endedAt\n      isLateEntry\n      status\n      previousRecordId\n      correctionReason\n    }\n    formName\n    formVersion\n    isImportant\n    questions\n    missing\n  }\n": typeof types.ExplanationRecordFieldsFragmentDoc,
    "\n  query ExplanationForms {\n    explanationForms {\n      ...ExplanationFormFields\n    }\n  }\n": typeof types.ExplanationFormsDocument,
    "\n  query ExplanationRecords($patientId: Long!) {\n    explanationRecords(patientId: $patientId) {\n      ...ExplanationRecordFields\n    }\n  }\n": typeof types.ExplanationRecordsDocument,
    "\n  mutation SaveExplanationForm($id: Long, $input: ExplanationFormInput!) {\n    saveExplanationForm(id: $id, input: $input) {\n      ...ExplanationFormFields\n    }\n  }\n": typeof types.SaveExplanationFormDocument,
    "\n  mutation ApproveExplanationForm($id: Long!) {\n    approveExplanationForm(id: $id) {\n      ...ExplanationFormFields\n    }\n  }\n": typeof types.ApproveExplanationFormDocument,
    "\n  mutation DeleteExplanationForm($id: Long!) {\n    deleteExplanationForm(id: $id)\n  }\n": typeof types.DeleteExplanationFormDocument,
    "\n  query FacilityFiling($id: Long!) {\n    facilityFiling(id: $id) {\n      canSubmit\n      formNumbers\n      standard {\n        id\n        name\n        notation\n      }\n      criteria {\n        from\n        to\n        months\n        shortage\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n  }\n": typeof types.FacilityFilingDocument,
    "\n  mutation RecalculateFacilityFiling($id: Long!) {\n    recalculateFacilityFiling(id: $id) {\n      canSubmit\n    }\n  }\n": typeof types.RecalculateFacilityFilingDocument,
    "\n  query ExportFacilityFiling($id: Long!) {\n    exportFacilityFiling(id: $id)\n  }\n": typeof types.ExportFacilityFilingDocument,
    "\n  mutation SubmitFacilityFiling($id: Long!, $submittedOn: Date) {\n    submitFacilityFiling(id: $id, submittedOn: $submittedOn) {\n      id\n    }\n  }\n": typeof types.SubmitFacilityFilingDocument,
    "\n  query WardStaffing($wardId: Long!, $yearMonth: String!) {\n    wardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n      nightExcessHours\n      nightExcessMonths\n      nightNurses\n      notice\n      nursingRatio\n      patientsFrom\n      patientsTo\n      report {\n        averageNightHours\n        averagePatients\n        nursesPerDay\n        requiredNurses\n        status\n      }\n      people {\n        countedHours\n        excludedHours\n        isNurse\n        nightExclusion\n        nightHours\n        staff {\n          id\n          name\n          occupation\n        }\n        shifts {\n          id\n          startsAt\n          endsAt\n          excludedMinutes\n          nightMinutes\n          isNightOnly\n        }\n      }\n    }\n  }\n": typeof types.WardStaffingDocument,
    "\n  mutation ImportNursingShifts(\n    $wardId: Long!\n    $yearMonth: String!\n    $nightStartsAt: String!\n    $csv: String!\n    $isCheckOnly: Boolean\n  ) {\n    importNursingShifts(\n      wardId: $wardId\n      yearMonth: $yearMonth\n      nightStartsAt: $nightStartsAt\n      csv: $csv\n      isCheckOnly: $isCheckOnly\n    ) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportNursingShiftsDocument,
    "\n  mutation CorrectNursingShift($id: Long!, $excludedMinutes: Int!, $nightMinutes: Int!) {\n    correctNursingShift(id: $id, excludedMinutes: $excludedMinutes, nightMinutes: $nightMinutes) {\n      meetsRatio\n    }\n  }\n": typeof types.CorrectNursingShiftDocument,
    "\n  mutation ConfirmWardStaffing($wardId: Long!, $yearMonth: String!) {\n    confirmWardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n    }\n  }\n": typeof types.ConfirmWardStaffingDocument,
    "\n  query ExportForm9($wardId: Long!, $yearMonth: String!) {\n    exportForm9(wardId: $wardId, yearMonth: $yearMonth)\n  }\n": typeof types.ExportForm9Document,
    "\n  mutation PrepareFacilityFiling($input: FacilityFilingInput!) {\n    prepareFacilityFiling(input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n": typeof types.PrepareFacilityFilingDocument,
    "\n  mutation RegisterAcceptedStandard($input: AcceptedStandardInput!) {\n    registerAcceptedStandard(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterAcceptedStandardDocument,
    "\n  mutation RegisterFacilityTask($input: FacilityTaskInput!) {\n    registerFacilityTask(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterFacilityTaskDocument,
    "\n  mutation EnterCriterionResult(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $numerator: Decimal!\n    $denominator: Decimal!\n  ) {\n    enterCriterionResult(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      numerator: $numerator\n      denominator: $denominator\n    ) {\n      id\n    }\n  }\n": typeof types.EnterCriterionResultDocument,
    "\n  mutation DecideFacilityCriterion(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $decision: FacilityCriterionResultDecision!\n  ) {\n    decideFacilityCriterion(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      decision: $decision\n    ) {\n      id\n    }\n  }\n": typeof types.DecideFacilityCriterionDocument,
    "\n  mutation CompleteFacilityTask($id: Long!) {\n    completeFacilityTask(id: $id) {\n      id\n    }\n  }\n": typeof types.CompleteFacilityTaskDocument,
    "\n  mutation AcceptFacilityFiling($id: Long!, $number: String!, $acceptedOn: Date!, $transitionalUntil: Date) {\n    acceptFacilityFiling(\n      id: $id\n      acceptanceNumber: $number\n      acceptedOn: $acceptedOn\n      transitionalUntil: $transitionalUntil\n    ) {\n      validFrom\n    }\n  }\n": typeof types.AcceptFacilityFilingDocument,
    "\n  mutation ReturnFacilityFiling($id: Long!, $reason: String!) {\n    returnFacilityFiling(id: $id, reason: $reason) {\n      id\n    }\n  }\n": typeof types.ReturnFacilityFilingDocument,
    "\n  mutation WithdrawFacilityStandard($id: Long!, $lastDay: Date!) {\n    withdrawFacilityStandard(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.WithdrawFacilityStandardDocument,
    "\n  mutation SaveFacilityFilingCopy($id: Long!, $storageKey: String!) {\n    saveFacilityFilingCopy(id: $id, storageKey: $storageKey) {\n      id\n    }\n  }\n": typeof types.SaveFacilityFilingCopyDocument,
    "\n  mutation RecalculateFacilityCriteria($yearMonth: String!) {\n    recalculateFacilityCriteria(yearMonth: $yearMonth) {\n      mark\n    }\n  }\n": typeof types.RecalculateFacilityCriteriaDocument,
    "\n  fragment CriterionFields on FacilityCriterion {\n    id\n    name\n    notation\n    comparison\n    threshold\n    formula\n    exclusion\n    formNumber\n    periodType\n  }\n": typeof types.CriterionFieldsFragmentDoc,
    "\n  fragment CriterionResultFields on FacilityCriterionResult {\n    value\n    numerator\n    denominator\n    judgement\n    decision\n    yearMonth\n  }\n": typeof types.CriterionResultFieldsFragmentDoc,
    "\n  fragment FacilityTaskFields on FacilityTask {\n    id\n    kind\n    dueOn\n    graceUntil\n    formNumber\n    facilityStandardId\n    completedOn\n  }\n": typeof types.FacilityTaskFieldsFragmentDoc,
    "\n  query FacilityStandards($yearMonth: String!) {\n    facilityStandards {\n      id\n      name\n      notation\n      status\n      wardId\n      acceptanceNumber\n      acceptedOn\n      submittedOn\n      validFrom\n      validTo\n      returnedReason\n      coveredNotations\n      copyStorageKey\n      nursingRatio\n      nursingNeedType\n      transitionalUntil\n      suspendedFrom\n      suspendedTo\n    }\n    facilityCriteriaStatus(yearMonth: $yearMonth) {\n      mark\n      standard {\n        id\n      }\n      criteria {\n        mark\n        isAutomatic\n        isUnconfirmed\n        margin\n        unmetMonths\n        toleratedMonths\n        changeDueOn\n        changeEffectiveFrom\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n    facilityTasks {\n      ...FacilityTaskFields\n    }\n    facilityTaskNotices {\n      daysLeft\n      task {\n        id\n      }\n    }\n  }\n": typeof types.FacilityStandardsDocument,
    "\n  query PatientFileFolders {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n": typeof types.PatientFileFoldersDocument,
    "\n  mutation UpdatePatientFile($id: Long!, $input: PatientFileInput!) {\n    updatePatientFile(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdatePatientFileDocument,
    "\n  mutation DeletePatientFile($id: Long!) {\n    deletePatientFile(id: $id, acceptsWarnings: true)\n  }\n": typeof types.DeletePatientFileDocument,
    "\n  query PatientFiles($patientId: Long!) {\n    patientFiles(patientId: $patientId) {\n      id\n      title\n      memo\n      mimeType\n      storageKey\n      uploadedAt\n      patientFileFolderId\n    }\n  }\n": typeof types.PatientFilesDocument,
    "\n  mutation SavePatientFile($patientId: Long!, $storageKey: String!, $input: PatientFileInput!) {\n    savePatientFile(patientId: $patientId, storageKey: $storageKey, input: $input) {\n      id\n    }\n  }\n": typeof types.SavePatientFileDocument,
    "\n  query ForeignMedicineCandidate($id: Long!) {\n    foreignMedicineCandidate(id: $id) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n": typeof types.ForeignMedicineCandidateDocument,
    "\n  mutation CheckForeignMedicine($id: Long!, $input: ForeignMedicineInput!) {\n    checkForeignMedicine(id: $id, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.CheckForeignMedicineDocument,
    "\n  mutation GiveUpForeignMedicine($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.GiveUpForeignMedicineDocument,
    "\n  fragment ForeignMedicineFields on ForeignMedicineView {\n    medicine {\n      id\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      isTraditional\n      sourceName\n      sourceUrl\n      checkedBy\n      checkedOn\n    }\n    ingredients {\n      id\n      name\n      strength\n      facilityMedicineId\n      facilityMedicineName\n    }\n    needsReview\n  }\n": typeof types.ForeignMedicineFieldsFragmentDoc,
    "\n  fragment PatientForeignMedicineFields on PatientForeignMedicineView {\n    record {\n      id\n      patientId\n      photoFileId\n      readText\n      usageByPatient\n      status\n      patientConfirmedAt\n      checkedBy\n      checkedAt\n      endedOn\n    }\n    medicine {\n      ...ForeignMedicineFields\n    }\n    matches {\n      ingredientName\n      facilityMedicineId\n      facilityMedicineName\n      currentOrders\n      allergyNames\n    }\n  }\n": typeof types.PatientForeignMedicineFieldsFragmentDoc,
    "\n  fragment ForeignMedicineReadingFields on ForeignMedicineReading {\n    result\n    madeBy\n    lines\n    candidate {\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      ingredients {\n        name\n        strength\n      }\n    }\n    known {\n      ...ForeignMedicineFields\n    }\n  }\n": typeof types.ForeignMedicineReadingFieldsFragmentDoc,
    "\n  query PatientForeignMedicines($patientId: Long!) {\n    patientForeignMedicines(patientId: $patientId) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.PatientForeignMedicinesDocument,
    "\n  mutation EndForeignMedicine($id: Long!, $endedOn: Date) {\n    endForeignMedicine(id: $id, endedOn: $endedOn) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.EndForeignMedicineDocument,
    "\n  mutation ConfirmForeignMedicineByPatient($id: Long!, $usageByPatient: String!) {\n    confirmForeignMedicineByPatient(id: $id, usageByPatient: $usageByPatient) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.ConfirmForeignMedicineByPatientDocument,
    "\n  mutation DeletePatientForeignMedicine($id: Long!) {\n    deletePatientForeignMedicine(id: $id)\n  }\n": typeof types.DeletePatientForeignMedicineDocument,
    "\n  mutation ReadForeignMedicine($storageKey: String!) {\n    readForeignMedicine(storageKey: $storageKey) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n": typeof types.ReadForeignMedicineDocument,
    "\n  mutation SavePatientForeignMedicine($patientId: Long!, $input: PatientForeignMedicineInput!) {\n    savePatientForeignMedicine(patientId: $patientId, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.SavePatientForeignMedicineDocument,
    "\n  mutation MarkForeignMedicineUnknown($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": typeof types.MarkForeignMedicineUnknownDocument,
    "\n  query InstitutionHintRules {\n    institutionHintRules {\n      itemName\n      checkedByName\n      registeredByName\n      origin\n      rule {\n        id\n        reviewAdjustmentId\n        returnReasonId\n        procedureCode\n        medicineCode\n        requirement\n        message\n        responsibleRole\n        status\n        validFrom\n        stoppedOn\n        stopReason\n        registeredAt\n      }\n    }\n  }\n": typeof types.InstitutionHintRulesDocument,
    "\n  query HintRuleDraft($reviewAdjustmentId: Long, $returnReasonId: Long) {\n    institutionHintRuleDraft(reviewAdjustmentId: $reviewAdjustmentId, returnReasonId: $returnReasonId) {\n      procedureCode\n      medicineCode\n      itemName\n      origin\n      requirement\n      message\n      responsibleRole\n      pastCount\n      pastPoints\n      nationalRules {\n        id\n        ruleType\n        source\n      }\n    }\n  }\n": typeof types.HintRuleDraftDocument,
    "\n  query TryHintRule($input: InstitutionHintRuleInput!) {\n    tryInstitutionHintRule(input: $input) {\n      matched\n      total\n      isTooMany\n      includesOriginal\n      examples {\n        serviceDate\n        sessionId\n        hospitalizationId\n        patient {\n          name\n          patientNumber\n        }\n      }\n    }\n  }\n": typeof types.TryHintRuleDocument,
    "\n  mutation SaveHintRule($id: Long, $input: InstitutionHintRuleInput!) {\n    saveInstitutionHintRule(id: $id, input: $input) {\n      origin\n    }\n  }\n": typeof types.SaveHintRuleDocument,
    "\n  mutation ActivateHintRule($id: Long!, $checkedBy: Long!, $validFrom: Date!) {\n    activateInstitutionHintRule(id: $id, checkedBy: $checkedBy, validFrom: $validFrom) {\n      origin\n    }\n  }\n": typeof types.ActivateHintRuleDocument,
    "\n  mutation StopHintRule($id: Long!, $reason: String!) {\n    stopInstitutionHintRule(id: $id, reason: $reason) {\n      origin\n    }\n  }\n": typeof types.StopHintRuleDocument,
    "\n  query HintStatistics($from: Date!, $to: Date!, $departmentId: Long, $isInpatient: Boolean) {\n    calculationHintStatistics(from: $from, to: $to, departmentId: $departmentId, isInpatient: $isInpatient) {\n      procedureCode\n      itemName\n      kind\n      shown\n      resolved\n      notDone\n      notApplicable\n      alreadyWritten\n      proceeded\n      confirmedPoints\n      needsReview\n      setting {\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n      }\n    }\n  }\n": typeof types.HintStatisticsDocument,
    "\n  query HintExcerpts($procedureCode: String!, $kind: CalculationHintKind!, $from: Date!, $to: Date!) {\n    hintExcerpts(procedureCode: $procedureCode, kind: $kind, from: $from, to: $to) {\n      serviceDate\n      text\n    }\n  }\n": typeof types.HintExcerptsDocument,
    "\n  query TryHintSetting($input: HintSettingInput!) {\n    tryHintSetting(input: $input) {\n      shownBefore\n      shownAfter\n    }\n  }\n": typeof types.TryHintSettingDocument,
    "\n  mutation SaveHintSetting($input: HintSettingInput!) {\n    saveHintSetting(input: $input) {\n      id\n    }\n  }\n": typeof types.SaveHintSettingDocument,
    "\n  query HintSettings {\n    hintSettings {\n      itemName\n      changedByName\n      isAbolished\n      setting {\n        id\n        procedureCode\n        kind\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n        validFrom\n      }\n    }\n  }\n": typeof types.HintSettingsDocument,
    "\n  fragment HintFields on CalculationHintView {\n    itemName\n    answeredByName\n    canAnswer\n    patient {\n      id\n      patientNumber\n      name\n    }\n    hint {\n      id\n      sessionId\n      hospitalizationId\n      serviceDate\n      lastServiceDate\n      hintKey\n      kind\n      severity\n      message\n      source\n      responsibleRole\n      status\n      answer\n      answeredAt\n    }\n  }\n": typeof types.HintFieldsFragmentDoc,
    "\n  mutation RefreshHints($sessionId: Long!) {\n    refreshCalculationHints(sessionId: $sessionId) {\n      isEnabled\n      isAvailable\n      hints {\n        ...HintFields\n      }\n    }\n  }\n": typeof types.RefreshHintsDocument,
    "\n  query Hints($sessionId: Long, $hospitalizationId: Long) {\n    calculationHints(sessionId: $sessionId, hospitalizationId: $hospitalizationId) {\n      ...HintFields\n    }\n  }\n": typeof types.HintsDocument,
    "\n  query OpenHints {\n    openCalculationHints {\n      ...HintFields\n    }\n  }\n": typeof types.OpenHintsDocument,
    "\n  mutation AnswerHint($id: Long!, $answer: CalculationHintAnswer!) {\n    answerCalculationHint(id: $id, answer: $answer) {\n      ...HintFields\n    }\n  }\n": typeof types.AnswerHintDocument,
    "\n  mutation ReassignHint($id: Long!, $responsibleRole: ResponsibleRole!) {\n    reassignCalculationHint(id: $id, responsibleRole: $responsibleRole) {\n      ...HintFields\n    }\n  }\n": typeof types.ReassignHintDocument,
    "\n  fragment InquiryFields on CalculationInquiryView {\n    doctorName\n    requestedByName\n    repliedByName\n    sessionId\n    hospitalizationId\n    source\n    overdueDays\n    patient {\n      id\n      patientNumber\n      name\n    }\n    inquiry {\n      id\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      subject\n      questionType\n      question\n      requestedAt\n      doctorId\n      dueOn\n      status\n      answer\n      reply\n      repliedAt\n    }\n  }\n": typeof types.InquiryFieldsFragmentDoc,
    "\n  query Inquiries(\n    $statuses: [CalculationInquiryStatus!]\n    $doctorId: Long\n    $sessionAccountingId: Long\n    $costCalendarId: Long\n  ) {\n    calculationInquiries(\n      statuses: $statuses\n      doctorId: $doctorId\n      sessionAccountingId: $sessionAccountingId\n      costCalendarId: $costCalendarId\n    ) {\n      ...InquiryFields\n    }\n  }\n": typeof types.InquiriesDocument,
    "\n  query InquiryDraft($problemReportId: Long!) {\n    calculationInquiryDraft(problemReportId: $problemReportId) {\n      serviceDate\n      subject\n      source\n      doctorId\n      dueOn\n      latestDueOn\n      sentCount\n      patient {\n        name\n        patientNumber\n      }\n    }\n  }\n": typeof types.InquiryDraftDocument,
    "\n  mutation SendInquiry($input: CalculationInquiryInput!) {\n    sendCalculationInquiry(input: $input) {\n      ...InquiryFields\n    }\n  }\n": typeof types.SendInquiryDocument,
    "\n  mutation ReplyInquiry($id: Long!, $answer: CalculationInquiryAnswer!, $reply: String) {\n    replyCalculationInquiry(id: $id, answer: $answer, reply: $reply) {\n      ...InquiryFields\n    }\n  }\n": typeof types.ReplyInquiryDocument,
    "\n  mutation FinishInquiry($id: Long!) {\n    finishCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n": typeof types.FinishInquiryDocument,
    "\n  mutation CancelInquiry($id: Long!) {\n    cancelCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n": typeof types.CancelInquiryDocument,
    "\n  query RecordRequirements($revisionId: Long!) {\n    recordRequirements(scoreTableRevisionId: $revisionId) {\n      id\n      calculationRuleId\n      role\n      name\n      keywords\n      recordKind\n      responsibleRole\n      source\n    }\n  }\n": typeof types.RecordRequirementsDocument,
    "\n  query RulesForRequirements($revisionId: Long!) {\n    calculationRules(scoreTableRevisionId: $revisionId) {\n      id\n      ruleType\n      medicalProcedureMasterId\n      needsRecord\n      needsDocument\n      source\n    }\n  }\n": typeof types.RulesForRequirementsDocument,
    "\n  mutation SaveRecordRequirement($id: Long, $input: RecordRequirementInput!) {\n    saveRecordRequirement(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveRecordRequirementDocument,
    "\n  mutation RemoveRecordRequirement($id: Long!) {\n    removeRecordRequirement(id: $id)\n  }\n": typeof types.RemoveRecordRequirementDocument,
    "\n  query TryRecordKeywords($keywords: String!, $text: String!) {\n    tryRecordKeywords(keywords: $keywords, text: $text) {\n      missing\n      warnings\n      found {\n        keyword\n        start\n        end\n      }\n    }\n  }\n": typeof types.TryRecordKeywordsDocument,
    "\n  mutation ImportInpatientCosts($hospitalizationId: Long!, $from: Date, $to: Date) {\n    importInpatientCosts(hospitalizationId: $hospitalizationId, from: $from, to: $to) {\n      id\n    }\n  }\n": typeof types.ImportInpatientCostsDocument,
    "\n  mutation ChangeCalendarCounts($unitId: Long!, $counts: [DailyCountInput!]!) {\n    changeCalendarCounts(calculationUnitId: $unitId, counts: $counts) {\n      totalPoints\n    }\n  }\n": typeof types.ChangeCalendarCountsDocument,
    "\n  mutation ChangeCalendarRow($change: CalendarUnitChangeInput!) {\n    changeCalendarRow(change: $change) {\n      totalPoints\n    }\n  }\n": typeof types.ChangeCalendarRowDocument,
    "\n  mutation LockCostCalendar($id: Long!) {\n    lockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n": typeof types.LockCostCalendarDocument,
    "\n  mutation UnlockCostCalendar($id: Long!) {\n    unlockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n": typeof types.UnlockCostCalendarDocument,
    "\n  mutation ResolveInpatientCostConflict($id: Long!, $resolution: CostSyncConflictResolution!) {\n    resolveInpatientCostConflict(conflictId: $id, resolution: $resolution) {\n      totalPoints\n    }\n  }\n": typeof types.ResolveInpatientCostConflictDocument,
    "\n  mutation SetHospitalizationInsurance($id: Long!, $combinationId: Long!, $startDate: Date!) {\n    setHospitalizationInsurance(hospitalizationId: $id, insuranceCombinationId: $combinationId, startDate: $startDate) {\n      insuranceName\n    }\n  }\n": typeof types.SetHospitalizationInsuranceDocument,
    "\n  mutation DeleteCostCalendar($id: Long!) {\n    deleteCostCalendar(id: $id)\n  }\n": typeof types.DeleteCostCalendarDocument,
    "\n  query CostCalendarRevisions($calendarId: Long!) {\n    costCalendarRevisions(calendarId: $calendarId) {\n      ...RevisionFields\n    }\n  }\n": typeof types.CostCalendarRevisionsDocument,
    "\n  query CalendarInvoice($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.CalendarInvoiceDocument,
    "\n  query CostCalendars($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n    hospitalization(id: $hospitalizationId) {\n      insuranceName\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      ward {\n        name\n      }\n      room {\n        name\n        bedCount\n      }\n      location {\n        bedPosition\n      }\n    }\n    movementHistory(hospitalizationId: $hospitalizationId) {\n      locations {\n        isCompleted\n        movedAt\n        wardId\n      }\n      departments {\n        isCompleted\n        startDate\n        departmentId\n      }\n    }\n  }\n": typeof types.CostCalendarsDocument,
    "\n  query CostCalendar($id: Long!) {\n    costCalendar(id: $id) {\n      totalPoints\n      dpcPoints\n      patientAmount\n      privateAmount\n      burdenProblems\n      missingDates\n      calendar {\n        id\n        yearMonth\n        isLocked\n        hospitalizationId\n      }\n      patient {\n        id\n        name\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        insuranceAmount\n        mealAmount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      rows {\n        departmentName\n        insuranceName\n        totalPoints\n        unit {\n          id\n          categoryCode\n          claimType\n          insuranceCombinationId\n          departmentId\n          isAutoCalculated\n          accidentSite\n          points\n          feeAmount\n          times\n        }\n        items {\n          ...ItemFields\n        }\n        days {\n          date\n          count\n        }\n      }\n      conflicts {\n        serviceDate\n        orderKind\n        conflict {\n          id\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n": typeof types.CostCalendarDocument,
    "\n  mutation CopyFromPreviousMonth($calendarId: Long!, $unitIds: [Long!]!) {\n    copyFromPreviousMonth(calendarId: $calendarId, calculationUnitIds: $unitIds) {\n      totalPoints\n    }\n  }\n": typeof types.CopyFromPreviousMonthDocument,
    "\n  query CostCalendarDay($calendarId: Long!, $date: Date!) {\n    costCalendarDay(calendarId: $calendarId, date: $date) {\n      totalPoints\n      units {\n        ...UnitFields\n      }\n      bundledItems {\n        calculationItemId\n        name\n        bundledBy\n        containers\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n": typeof types.CostCalendarDayDocument,
    "\n  mutation EditCalendarDay(\n    $calendarId: Long!\n    $date: Date!\n    $changes: [CalendarUnitChangeInput!]\n    $additions: [CalculationUnitInput!]\n  ) {\n    editCalendarDay(calendarId: $calendarId, date: $date, changes: $changes, additions: $additions) {\n      totalPoints\n    }\n  }\n": typeof types.EditCalendarDayDocument,
    "\n  fragment DpcClass on DpcClassification {\n    code\n    diseaseName\n    day1\n    day2\n    day3\n    points1\n    points2\n    points3\n    isFeeForService\n  }\n": typeof types.DpcClassFragmentDoc,
    "\n  query DpcCoding($hospitalizationId: Long!) {\n    dpcCoding(hospitalizationId: $hospitalizationId) {\n      periodStart\n      isSameSeries\n      obstacles\n      doubts\n      feeForServiceReason\n      feeForServiceTreatments\n      bundledTreatments\n      coding {\n        status\n        decidedAt\n      }\n      classification {\n        ...DpcClass\n      }\n      candidates {\n        judgements\n        classification {\n          ...DpcClass\n        }\n      }\n      stage {\n        period\n        dayNumber\n        points\n      }\n      diseases {\n        disease {\n          id\n          displayName\n          dpcRole\n        }\n        master {\n          icd10Code\n        }\n      }\n      monthlyAmounts {\n        id\n        yearMonth\n        days1\n        days2\n        days3\n        points\n        adjustmentPoints\n      }\n    }\n  }\n": typeof types.DpcCodingDocument,
    "\n  mutation DecideDpcCoding($hospitalizationId: Long!, $code: String) {\n    decideDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n": typeof types.DecideDpcCodingDocument,
    "\n  mutation ConfirmDpcCoding($hospitalizationId: Long!, $code: String) {\n    confirmDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n": typeof types.ConfirmDpcCodingDocument,
    "\n  mutation SwitchDpcToFeeForService($hospitalizationId: Long!, $reason: String!) {\n    switchDpcToFeeForService(hospitalizationId: $hospitalizationId, reason: $reason) {\n      periodStart\n    }\n  }\n": typeof types.SwitchDpcToFeeForServiceDocument,
    "\n  query EstimateInpatientCharges($hospitalizationId: Long!, $through: Date!) {\n    estimateInpatientCharges(hospitalizationId: $hospitalizationId, through: $through) {\n      totalAmount\n      months {\n        yearMonth\n        points\n        amount\n        problems\n      }\n    }\n  }\n": typeof types.EstimateInpatientChargesDocument,
    "\n  query InpatientBillings($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      redProblems\n      calendar {\n        id\n        isLocked\n      }\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n        status\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": typeof types.InpatientBillingsDocument,
    "\n  query FailedCostSyncs($date: Date!) {\n    inpatientCostSyncs(date: $date, status: \"失敗\") {\n      patient {\n        id\n        name\n      }\n    }\n  }\n": typeof types.FailedCostSyncsDocument,
    "\n  mutation StartInvoiceBatch($calendarIds: [Long!]!) {\n    startInpatientInvoiceBatch(costCalendarIds: $calendarIds) {\n      batch {\n        id\n      }\n    }\n  }\n": typeof types.StartInvoiceBatchDocument,
    "\n  mutation CreateInpatientInvoice($calendarId: Long!, $overriddenAmount: Decimal, $overriddenMealAmount: Decimal) {\n    createInpatientInvoice(\n      costCalendarId: $calendarId\n      overriddenAmount: $overriddenAmount\n      overriddenMealAmount: $overriddenMealAmount\n    ) {\n      calendar {\n        id\n      }\n    }\n  }\n": typeof types.CreateInpatientInvoiceDocument,
    "\n  mutation ConfirmInpatientInvoices($ids: [Long!]!) {\n    confirmInpatientInvoices(invoiceIds: $ids) {\n      calendar {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmInpatientInvoicesDocument,
    "\n  mutation CancelInpatientInvoice($id: Long!) {\n    cancelInpatientInvoice(invoiceId: $id) {\n      calendar {\n        id\n      }\n    }\n  }\n": typeof types.CancelInpatientInvoiceDocument,
    "\n  mutation PrintInpatientInvoices($ids: [Long!]!) {\n    printInpatientInvoices(invoiceIds: $ids) {\n      skippedInvoiceIds\n      documents {\n        ...InpatientDocument\n      }\n    }\n  }\n": typeof types.PrintInpatientInvoicesDocument,
    "\n  mutation ImportLabResults($csv: String!, $isCheckOnly: Boolean!) {\n    importLabTestResults(csv: $csv, isCheckOnly: $isCheckOnly) {\n      accepted {\n        line\n        orderId\n        labTestName\n        value\n        abnormalFlag\n      }\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportLabResultsDocument,
    "\n  query LabResults($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          orderId\n          testedOn\n          isWaiting\n          result {\n            value\n            abnormalFlag\n            comment\n          }\n        }\n      }\n    }\n  }\n": typeof types.LabResultsDocument,
    "\n  query LabResultSheet($orderId: Long!, $patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResultSheet(orderId: $orderId) {\n      entries {\n        category\n        enteredByName\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        result {\n          value\n          abnormalFlag\n          comment\n          source\n          enteredAt\n        }\n      }\n    }\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      rows {\n        labTest {\n          id\n        }\n        cells {\n          testedOn\n          result {\n            value\n          }\n        }\n      }\n    }\n  }\n": typeof types.LabResultSheetDocument,
    "\n  mutation EnterLabResults($orderId: Long!, $results: [LabTestResultInput!]!) {\n    enterLabTestResults(orderId: $orderId, results: $results) {\n      order {\n        id\n      }\n    }\n  }\n": typeof types.EnterLabResultsDocument,
    "\n  query LabResultHistory($orderId: Long!, $labTestId: Long!) {\n    labTestResultHistory(orderId: $orderId, labTestId: $labTestId) {\n      enteredByName\n      result {\n        id\n        value\n        enteredAt\n      }\n    }\n  }\n": typeof types.LabResultHistoryDocument,
    "\n  mutation SavePatientLanguage($patientId: Long!, $input: PatientLanguageInput!) {\n    savePatientLanguage(patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n": typeof types.SavePatientLanguageDocument,
    "\n  fragment PatientLanguageFields on PatientLanguage {\n    patientId\n    spokenLanguage\n    needsInterpreter\n    careRequest\n    names {\n      id\n      kind\n      name\n      source\n      confirmedBy\n      confirmedAt\n    }\n    suggestedName\n    unagreedExplanations\n  }\n": typeof types.PatientLanguageFieldsFragmentDoc,
    "\n  query PatientLanguage($patientId: Long!) {\n    patientLanguage(patientId: $patientId) {\n      ...PatientLanguageFields\n    }\n  }\n": typeof types.PatientLanguageDocument,
    "\n  query PatientLanguages($patientIds: [Long!]!) {\n    patientLanguages(patientIds: $patientIds) {\n      ...PatientLanguageFields\n    }\n  }\n": typeof types.PatientLanguagesDocument,
    "\n  mutation SavePatientName($id: Long, $patientId: Long!, $input: PatientNameInput!) {\n    savePatientName(id: $id, patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n": typeof types.SavePatientNameDocument,
    "\n  mutation DeletePatientName($id: Long!) {\n    deletePatientName(id: $id) {\n      ...PatientLanguageFields\n    }\n  }\n": typeof types.DeletePatientNameDocument,
    "\n  query SimilarPatients($name: String!, $birthDate: Date) {\n    similarPatients(name: $name, birthDate: $birthDate) {\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          birthDate\n          address\n        }\n      }\n      matchedKind\n      matchedName\n      isSameBirthDate\n    }\n  }\n": typeof types.SimilarPatientsDocument,
    "\n  mutation AcceptInvitation($email: String!, $invitationCode: String!, $password: String!) {\n    acceptInvitation(email: $email, invitationCode: $invitationCode, password: $password)\n  }\n": typeof types.AcceptInvitationDocument,
    "\n  mutation ActivateAccount($email: String!, $otp: String!) {\n    activateAccount(email: $email, otp: $otp)\n  }\n": typeof types.ActivateAccountDocument,
    "\n  mutation RequestPasswordReset($email: String!) {\n    requestPasswordReset(email: $email)\n  }\n": typeof types.RequestPasswordResetDocument,
    "\n  mutation ResetPassword($email: String!, $code: String!, $password: String!) {\n    resetPassword(email: $email, code: $code, password: $password)\n  }\n": typeof types.ResetPasswordDocument,
    "\n  query MeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n      }\n    }\n  }\n": typeof types.MeasurementCategoriesDocument,
    "\n  mutation SaveMeasurement($patientId: Long!, $input: MeasurementInput!) {\n    saveMeasurement(patientId: $patientId, input: $input) {\n      recordedBy\n    }\n  }\n": typeof types.SaveMeasurementDocument,
    "\n  mutation UpdateMeasurement($id: Long!, $values: [MeasurementValueInput!]!, $recordedAt: DateTime) {\n    updateMeasurement(id: $id, values: $values, recordedAt: $recordedAt) {\n      recordedBy\n    }\n  }\n": typeof types.UpdateMeasurementDocument,
    "\n  mutation DeleteMeasurement($id: Long!) {\n    deleteMeasurement(id: $id) {\n      recordedBy\n    }\n  }\n": typeof types.DeleteMeasurementDocument,
    "\n  query MeasurementRevisions($id: Long!) {\n    measurementRevisions(measurementRecordId: $id) {\n      editedBy\n      revision {\n        id\n        editedAt\n        content\n      }\n    }\n  }\n": typeof types.MeasurementRevisionsDocument,
    "\n  query MeasurementSheet($patientId: Long!, $categoryId: Long!) {\n    measurementSheet(patientId: $patientId, measurementCategoryId: $categoryId) {\n      items {\n        isVisible\n        item {\n          id\n          name\n          section\n          unit\n          description\n          inputType\n          decimalPlaces\n          isRequired\n          acceptsOutOfRange\n          aggregateMethod\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        options {\n          label\n          score\n        }\n      }\n    }\n  }\n": typeof types.MeasurementSheetDocument,
    "\n  query Measurements($patientId: Long!, $categoryId: Long!, $from: Date!, $to: Date!) {\n    measurements(patientId: $patientId, measurementCategoryId: $categoryId, from: $from, to: $to) {\n      recordedBy\n      updatedBy\n      record {\n        id\n        recordedAt\n        updatedAt\n      }\n      values {\n        measurementItemId\n        value\n        memo\n        abnormalFlag\n      }\n    }\n  }\n": typeof types.MeasurementsDocument,
    "\n  query StayForMedicalCategory($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        wardType\n      }\n    }\n  }\n": typeof types.StayForMedicalCategoryDocument,
    "\n  query MedicalCategories($hospitalizationId: Long!) {\n    medicalCategories(hospitalizationId: $hospitalizationId) {\n      id\n      medicalCategory\n      targetCategory\n      startDate\n      endDate\n    }\n  }\n": typeof types.MedicalCategoriesDocument,
    "\n  mutation RegisterMedicalCategory($hospitalizationId: Long!, $input: MedicalCategoryInput!) {\n    registerMedicalCategory(hospitalizationId: $hospitalizationId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterMedicalCategoryDocument,
    "\n  mutation UpdateMedicalCategory($id: Long!, $input: MedicalCategoryInput!) {\n    updateMedicalCategory(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateMedicalCategoryDocument,
    "\n  mutation SetItemVisibility($patientId: Long!, $itemId: Long!, $isVisible: Boolean!) {\n    setMeasurementItemVisibility(patientId: $patientId, measurementItemId: $itemId, isVisible: $isVisible) {\n      isVisible\n    }\n  }\n": typeof types.SetItemVisibilityDocument,
    "\n  query AllergiesForOrder($patientId: Long!, $kind: OrderKind!) {\n    allergiesForOrder(patientId: $patientId, kind: $kind) {\n      category\n      isNone\n      isUnconfirmed\n      active {\n        name\n      }\n    }\n  }\n": typeof types.AllergiesForOrderDocument,
    "\n  fragment PrescriptionSheet on PrescriptionSheet {\n    title\n    exchangeNumber\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientName\n    patientBirthDate\n    patientAddress\n    doctorName\n    narcoticLicenseNumber\n    issuedOn\n    validUntil\n    refillCount\n    insurerNumber\n    insuranceSymbol\n    insuranceNumber\n    relationship\n    subsidies {\n      payerNumber\n      recipientNumber\n    }\n    lines\n    remarks\n  }\n": typeof types.PrescriptionSheetFragmentDoc,
    "\n  query PrescriptionIssues($orderId: Long!) {\n    prescriptionIssues(orderId: $orderId) {\n      id\n      issueType\n      registeredAt\n      status\n      exchangeNumber\n    }\n  }\n": typeof types.PrescriptionIssuesDocument,
    "\n  query PrescriptionSheet($orderId: Long!) {\n    prescriptionSheet(orderId: $orderId) {\n      ...PrescriptionSheet\n    }\n  }\n": typeof types.PrescriptionSheetDocument,
    "\n  mutation IssuePrescription($orderId: Long!, $issueType: ElectronicPrescriptionIssueType!) {\n    issuePrescription(orderId: $orderId, issueType: $issueType) {\n      notice\n      sheet {\n        ...PrescriptionSheet\n      }\n    }\n  }\n": typeof types.IssuePrescriptionDocument,
    "\n  mutation AuthenticateWithHpki($pin: String!) {\n    authenticateWithHpki(pin: $pin)\n  }\n": typeof types.AuthenticateWithHpkiDocument,
    "\n  mutation CancelPrescriptionIssue($id: Long!) {\n    cancelPrescriptionIssue(id: $id) {\n      id\n    }\n  }\n": typeof types.CancelPrescriptionIssueDocument,
    "\n  query SearchMedicines($keyword: String!, $on: Date) {\n    searchMedicines(keyword: $keyword, on: $on) {\n      facilityMedicine {\n        id\n        name\n        unit\n        dosageForms\n        bloodKind\n      }\n      medicine {\n        isNarcotic\n        isSelfInjectable\n        maxDays\n      }\n    }\n  }\n": typeof types.SearchMedicinesDocument,
    "\n  query SearchPhysiologicalTests($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchPhysiologicalTests(keyword: $keyword, on: $on, setting: $setting) {\n      code\n      name\n      sectionCode\n      points\n      pointType\n      itemKind\n    }\n  }\n": typeof types.SearchPhysiologicalTestsDocument,
    "\n  query SearchAccountingItems($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchAccountingItems(keyword: $keyword, on: $on, setting: $setting) {\n      totalProcedures\n      procedures {\n        code\n        name\n        sectionCode\n        points\n        pointType\n        itemKind\n      }\n      medicines {\n        facilityMedicine {\n          id\n          name\n          unit\n        }\n        medicine {\n          code\n        }\n      }\n      equipment {\n        code\n        name\n        unit\n      }\n      nonInsuredServices {\n        id\n        name\n      }\n    }\n  }\n": typeof types.SearchAccountingItemsDocument,
    "\n  query SearchNationalMedicines($keyword: String!, $on: Date) {\n    searchNationalMedicines(keyword: $keyword, on: $on) {\n      code\n      name\n      unit\n      price\n      dosageForm\n    }\n  }\n": typeof types.SearchNationalMedicinesDocument,
    "\n  query SearchComments($keyword: String!) {\n    searchComments(keyword: $keyword) {\n      code\n      text\n      needsValue\n    }\n  }\n": typeof types.SearchCommentsDocument,
    "\n    mutation OrderPrescription($header: OrderHeaderInput!, $input: PrescriptionInput!) {\n      orderPrescription(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderPrescriptionDocument,
    "\n    mutation OrderInjection($header: OrderHeaderInput!, $input: InjectionInput!) {\n      orderInjection(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderInjectionDocument,
    "\n    mutation OrderLabTests($header: OrderHeaderInput!, $input: LabTestOrderInput!) {\n      orderLabTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderLabTestsDocument,
    "\n    mutation OrderPhysiologicalTests($header: OrderHeaderInput!, $input: PhysiologicalOrderInput!) {\n      orderPhysiologicalTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderPhysiologicalTestsDocument,
    "\n    mutation OrderImaging($header: OrderHeaderInput!, $input: ImagingOrderInput!) {\n      orderImaging(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderImagingDocument,
    "\n    mutation OrderRehabilitation($header: OrderHeaderInput!, $input: RehabilitationInput!) {\n      orderRehabilitation(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderRehabilitationDocument,
    "\n    mutation OrderMeal($header: OrderHeaderInput!, $input: MealOrderInput!) {\n      orderMeal(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderMealDocument,
    "\n    mutation RequestAccounting($header: OrderHeaderInput!, $input: AccountingRequestInput!) {\n      requestAccounting(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.RequestAccountingDocument,
    "\n    mutation OrderTransfusion($header: OrderHeaderInput!, $input: TransfusionInput!) {\n      orderTransfusion(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.OrderTransfusionDocument,
    "\n    mutation ChangePrescription($id: Long!, $change: OrderChangeInput!, $input: PrescriptionInput!) {\n      changePrescription(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangePrescriptionDocument,
    "\n    mutation ChangeInjection($id: Long!, $change: OrderChangeInput!, $input: InjectionInput!) {\n      changeInjection(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeInjectionDocument,
    "\n    mutation ChangeLabTests($id: Long!, $change: OrderChangeInput!, $input: LabTestOrderInput!) {\n      changeLabTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeLabTestsDocument,
    "\n    mutation ChangePhysiologicalTests($id: Long!, $change: OrderChangeInput!, $input: PhysiologicalOrderInput!) {\n      changePhysiologicalTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangePhysiologicalTestsDocument,
    "\n    mutation ChangeImaging($id: Long!, $change: OrderChangeInput!, $input: ImagingOrderInput!) {\n      changeImaging(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeImagingDocument,
    "\n    mutation ChangeMeal($id: Long!, $change: OrderChangeInput!, $input: MealOrderInput!) {\n      changeMeal(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeMealDocument,
    "\n    mutation ChangeAccountingRequest($id: Long!, $change: OrderChangeInput!, $input: AccountingRequestInput!) {\n      changeAccountingRequest(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeAccountingRequestDocument,
    "\n    mutation ChangeTransfusion($id: Long!, $change: OrderChangeInput!, $input: TransfusionInput!) {\n      changeTransfusion(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": typeof types.ChangeTransfusionDocument,
    "\n  mutation UpdateRehabilitation($orderId: Long!, $startDate: Date!, $note: String, $input: RehabilitationInput!) {\n    updateRehabilitation(orderId: $orderId, startDate: $startDate, note: $note, input: $input) {\n      doctorName\n    }\n  }\n": typeof types.UpdateRehabilitationDocument,
    "\n  mutation ConfirmOrderCancellation($id: Long!) {\n    confirmOrderCancellation(id: $id) {\n      doctorName\n    }\n  }\n": typeof types.ConfirmOrderCancellationDocument,
    "\n  mutation JudgeOtcSimilar($orderRpItemId: Long!, $input: OtcJudgementInput!) {\n    judgeOtcSimilar(orderRpItemId: $orderRpItemId, input: $input) {\n      doctorName\n    }\n  }\n": typeof types.JudgeOtcSimilarDocument,
    "\n  query StandardRehabilitationLimit(\n    $diseaseCategory: RehabilitationOrderDetailDiseaseCategory!\n    $startDateForLimit: Date!\n  ) {\n    standardRehabilitationLimit(diseaseCategory: $diseaseCategory, startDateForLimit: $startDateForLimit)\n  }\n": typeof types.StandardRehabilitationLimitDocument,
    "\n  query OrderMasters($on: Date!, $patientId: Long!, $hasPatient: Boolean!, $needsBlood: Boolean!) {\n    labTests(on: $on, onlyOrderable: true) {\n      id\n      name\n      resultCategory\n    }\n    imagingDevices(on: $on) {\n      id\n      name\n      method\n    }\n    imagingOptions(on: $on) {\n      id\n      kind\n      name\n      method\n      hasLaterality\n    }\n    mealItems(on: $on) {\n      id\n      category\n      name\n    }\n    patientDiseases(patientId: $patientId) @include(if: $hasPatient) {\n      disease {\n        id\n        displayName\n        endDate\n      }\n    }\n    transfusionReadiness(patientId: $patientId) @include(if: $hasPatient) {\n      consentFiles {\n        id\n        title\n      }\n    }\n    facilityMedicines(on: $on) @include(if: $needsBlood) {\n      facilityMedicine {\n        id\n        name\n        bloodKind\n      }\n    }\n  }\n": typeof types.OrderMastersDocument,
    "\n  mutation CancelOrder($id: Long!, $reason: String!) {\n    cancelOrder(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n": typeof types.CancelOrderDocument,
    "\n  mutation DiscontinueOrder($id: Long!, $from: Date!, $rpNumber: Int, $reason: String) {\n    discontinueOrder(id: $id, from: $from, rpNumber: $rpNumber, reason: $reason) {\n      doctorName\n    }\n  }\n": typeof types.DiscontinueOrderDocument,
    "\n  mutation DecideOrderDate($id: Long!, $date: Date!) {\n    decideOrderDate(id: $id, date: $date) {\n      doctorName\n    }\n  }\n": typeof types.DecideOrderDateDocument,
    "\n  query OrderHistory($orderId: Long!) {\n    orderHistory(orderId: $orderId) {\n      changedAt\n      changedBy\n      status\n      reason\n      changes\n    }\n  }\n": typeof types.OrderHistoryDocument,
    "\n  fragment RpFields on RpView {\n    usageName\n    rp {\n      id\n      rpNumber\n      dosageForm\n      prescriptionType\n      dispensing\n      dosageUsageId\n      usageNote\n      isAsNeeded\n      days\n      repeatCount\n      intervalDays\n      isExcludedFromPolypharmacy\n      dispensingInstruction\n      bodySite\n      excessReason\n      injectionTechnique\n      infusionRate\n      isSlidingScale\n      discontinuedFrom\n    }\n    timings {\n      scheduledTime\n      timing\n    }\n    items {\n      code\n      name\n      isNarcotic\n      item {\n        id\n        facilityMedicineId\n        equipmentMasterId\n        dose\n        unit\n        billingQuantity\n        isBroughtIn\n        isWardStock\n        genericSubstitution\n        noSubstitutionReason\n        selectedTreatmentReason\n        comment\n        isCommentPrinted\n      }\n      otcSimilarJudgement {\n        result\n        exemptReason\n        evidence\n        useStartedOn\n      }\n    }\n  }\n": typeof types.RpFieldsFragmentDoc,
    "\n  fragment OrderContentFields on OrderContent {\n    __typename\n    ... on Prescription {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on Injection {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on LabTestContent {\n      tests: items {\n        item {\n          isUrgent\n        }\n        labTest {\n          id\n          name\n        }\n      }\n    }\n    ... on PhysiologicalContent {\n      procedures: items {\n        item {\n          comment\n        }\n        procedure {\n          code\n          name\n        }\n      }\n    }\n    ... on ImagingContent {\n      imaging: detail {\n        imagingDeviceId\n        modality\n        bodyPartOptionId\n        bodyPart\n        laterality\n        directions\n        imageCount\n        condition\n        contrastMethod\n        contrastMedicineId\n        contrastQuantity\n        supplement\n      }\n      contrastMedicine {\n        id\n        name\n        unit\n      }\n    }\n    ... on RehabilitationContent {\n      rehabilitation: detail {\n        diseaseCategory\n        patientDiseaseId\n        startReason\n        startDateForLimit\n        hasPt\n        hasOt\n        hasSt\n        ptContent\n        otContent\n        stContent\n        complication\n        contraindication\n        goal\n        location\n        planEvaluatedOn\n        additionTarget\n        additionStartReason\n        additionStartDate\n        earlyAdditionAdmissionDate\n        previousAdmissionDate\n        isTransferredIn\n      }\n      disease {\n        displayName\n      }\n      acutePeriods {\n        state\n        isSuspected\n        startedOn\n        endedOn\n      }\n      additionPeriods {\n        addition\n        to\n      }\n    }\n    ... on MealContent {\n      meal: detail {\n        startTiming\n        endTiming\n        dietItemId\n        specialDietKind\n        specialDietDisease\n        isOnlyTubeProduct\n        stapleItemId\n        sideItemId\n        tubeItemId\n        drinkItemId\n        caution\n      }\n      diet {\n        name\n      }\n      staple {\n        name\n      }\n      side {\n        name\n      }\n      tube {\n        name\n      }\n      drink {\n        name\n      }\n    }\n    ... on AccountingRequestContent {\n      undecided {\n        sectionCode\n        name\n        choiceValues\n        quantity\n        note\n      }\n      requests: items {\n        code\n        name\n        item {\n          medicalProcedureMasterId\n          facilityMedicineId\n          equipmentMasterId\n          nonInsuredServiceId\n          quantity\n          minutes\n          note\n        }\n      }\n    }\n    ... on TransfusionContent {\n      transfusion: detail {\n        facilityMedicineId\n        product\n        units\n        scheduledTime\n        bloodTypeConfirmed\n        consentFileId\n        emergencyReason\n      }\n      bags\n      medicine {\n        unit\n      }\n    }\n  }\n": typeof types.OrderContentFieldsFragmentDoc,
    "\n  fragment OrderFields on OrderView {\n    createdByName\n    doctorName\n    order {\n      id\n      kind\n      scope\n      status\n      sessionId\n      hospitalizationId\n      patientId\n      doctorId\n      createdBy\n      startDate\n      endDate\n      note\n      refillCount\n      insuranceCombinationId\n    }\n    content {\n      ...OrderContentFields\n    }\n  }\n": typeof types.OrderFieldsFragmentDoc,
    "\n  query OtcSimilarCheck($patientId: Long!, $medicineIds: [Long!]!, $isInpatient: Boolean!, $on: Date!) {\n    otcSimilarCheck(patientId: $patientId, facilityMedicineIds: $medicineIds, isInpatient: $isInpatient, on: $on) {\n      automaticReason\n      pregnancyNotice\n      pregnancyAnswer {\n        answeredOn\n        pregnancy\n        isLactating\n        method\n      }\n      medicines {\n        facilityMedicineId\n        suggestedResult\n        usedSince\n        longTermFrom\n        master {\n          isExemptForPregnancy\n          isExemptForLactation\n          longTermCondition\n        }\n        exemptIndications {\n          indication\n        }\n        previous {\n          prescribedOn\n          judgement {\n            result\n            exemptReason\n          }\n        }\n      }\n    }\n  }\n": typeof types.OtcSimilarCheckDocument,
    "\n  query PatientOrders($patientId: Long!, $kind: OrderKind, $after: Long) {\n    patientOrders(patientId: $patientId, kind: $kind, includesCancelled: true, after: $after) {\n      hasMoreEnded\n      activeOrders {\n        ...OrderFields\n      }\n      endedOrders {\n        ...OrderFields\n      }\n    }\n  }\n": typeof types.PatientOrdersDocument,
    "\n  mutation RecordPregnancyAnswer($patientId: Long!, $input: PregnancyAnswerInput!) {\n    recordPregnancyAnswer(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RecordPregnancyAnswerDocument,
    "\n  query PrescriptionSettings($on: Date!) {\n    dosageUsages(on: $on) {\n      id\n      name\n      isAsNeeded\n    }\n    hospitalSettings {\n      medicalInstitution {\n        isRefillEnabled\n      }\n    }\n  }\n": typeof types.PrescriptionSettingsDocument,
    "\n  query PrescriptionDefaults($hospitalizationId: Long!) {\n    prescriptionDefaults(hospitalizationId: $hospitalizationId) {\n      prescriptionType\n      startDate\n      days\n    }\n  }\n": typeof types.PrescriptionDefaultsDocument,
    "\n  query ProcedureChoices($sectionCode: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    procedureChoices(sectionCode: $sectionCode, on: $on, setting: $setting) {\n      values {\n        name\n        options\n      }\n      procedures {\n        code\n        name\n        points\n        itemKind\n        choiceCondition\n      }\n    }\n  }\n": typeof types.ProcedureChoicesDocument,
    "\n  query SessionOrders($sessionId: Long!) {\n    orders(sessionId: $sessionId) {\n      ...OrderFields\n    }\n  }\n": typeof types.SessionOrdersDocument,
    "\n  query OrderSetChoices($patientId: Long!, $on: Date!) {\n    orderSets(patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        kind\n        name\n        orderSetFolderId\n      }\n      items {\n        itemKind\n      }\n    }\n    orderSetFolders {\n      id\n      name\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n": typeof types.OrderSetChoicesDocument,
    "\n  query ExpandedSet($id: Long!, $patientId: Long!, $startDate: Date!) {\n    expandOrderSet(orderSetId: $id, patientId: $patientId, startDate: $startDate) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n": typeof types.ExpandedSetDocument,
    "\n  mutation ApplyOrderSet($id: Long!, $header: OrderHeaderInput!, $items: [OrderSetItemInput!]!, $documentTypeId: Long) {\n    applyOrderSet(orderSetId: $id, header: $header, items: $items, clinicalDocumentTypeId: $documentTypeId) {\n      orders {\n        doctorName\n      }\n    }\n  }\n": typeof types.ApplyOrderSetDocument,
    "\n  fragment PatientAlerts on PatientAlerts {\n    allergyNames\n    hasInfection\n  }\n": typeof types.PatientAlertsFragmentDoc,
    "\n  query PatientInfections($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      infections {\n        id\n        name\n        isSuspected\n        startedOn\n        endedOn\n      }\n    }\n  }\n": typeof types.PatientInfectionsDocument,
    "\n  mutation ChangeBurdenRate($id: Long!, $burdenRate: Int!, $effectiveFrom: Date!) {\n    changeBurdenRate(id: $id, burdenRate: $burdenRate, effectiveFrom: $effectiveFrom) {\n      warnings\n    }\n  }\n": typeof types.ChangeBurdenRateDocument,
    "\n  mutation RecordOtherPayment($patientSubsidyId: Long!, $amount: Decimal!, $paidOn: Date!) {\n    recordOtherInstitutionPayment(patientSubsidyId: $patientSubsidyId, amount: $amount, paidOn: $paidOn) {\n      id\n    }\n  }\n": typeof types.RecordOtherPaymentDocument,
    "\n  mutation RemoveOtherPayment($id: Long!) {\n    removeOtherInstitutionPayment(id: $id)\n  }\n": typeof types.RemoveOtherPaymentDocument,
    "\n  mutation RegisterAllergy($patientId: Long!, $input: AllergyInput!) {\n    registerPatientAllergy(patientId: $patientId, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n": typeof types.RegisterAllergyDocument,
    "\n  mutation UpdateAllergy($id: Long!, $input: AllergyInput!) {\n    updatePatientAllergy(id: $id, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n": typeof types.UpdateAllergyDocument,
    "\n  mutation DeleteAllergy($id: Long!) {\n    deletePatientAllergy(id: $id) {\n      allergies {\n        id\n      }\n    }\n  }\n": typeof types.DeleteAllergyDocument,
    "\n  mutation RegisterInfection($patientId: Long!, $input: InfectionInput!) {\n    registerPatientInfection(patientId: $patientId, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n": typeof types.RegisterInfectionDocument,
    "\n  mutation UpdateInfection($id: Long!, $input: InfectionInput!) {\n    updatePatientInfection(id: $id, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n": typeof types.UpdateInfectionDocument,
    "\n  mutation DeleteInfection($id: Long!) {\n    deletePatientInfection(id: $id) {\n      infections {\n        id\n      }\n    }\n  }\n": typeof types.DeleteInfectionDocument,
    "\n  query PatientPrecautions($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      allergies {\n        id\n        category\n        name\n        medicineCode\n        startedOn\n        endedOn\n      }\n      infections {\n        id\n        name\n        isSuspected\n        isDisclosed\n        startedOn\n        endedOn\n      }\n      statuses {\n        category\n        isNone\n        isUnconfirmed\n        lastRecordedBy\n        lastRecord {\n          id\n          kind\n          recordedAt\n          recordedBy\n        }\n        active {\n          name\n        }\n      }\n    }\n  }\n": typeof types.PatientPrecautionsDocument,
    "\n  mutation ConfirmAllergies($patientId: Long!, $category: PatientAllergyCategory!) {\n    confirmAllergies(patientId: $patientId, category: $category) {\n      statuses {\n        category\n      }\n    }\n  }\n": typeof types.ConfirmAllergiesDocument,
    "\n  mutation CancelAllergyConfirmation($id: Long!) {\n    cancelAllergyConfirmation(id: $id) {\n      statuses {\n        category\n      }\n    }\n  }\n": typeof types.CancelAllergyConfirmationDocument,
    "\n  mutation RegisterHealthInsurance($patientId: Long!, $input: HealthInsuranceInput!) {\n    registerHealthInsurance(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n": typeof types.RegisterHealthInsuranceDocument,
    "\n  mutation UpdateHealthInsurance($id: Long!, $input: HealthInsuranceInput!) {\n    updateHealthInsurance(id: $id, input: $input) {\n      warnings\n    }\n  }\n": typeof types.UpdateHealthInsuranceDocument,
    "\n  mutation RegisterAccidentInsurance($patientId: Long!, $input: AccidentInsuranceInput!) {\n    registerAccidentInsurance(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterAccidentInsuranceDocument,
    "\n  mutation UpdateAccidentInsurance($id: Long!, $input: AccidentInsuranceInput!) {\n    updateAccidentInsurance(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateAccidentInsuranceDocument,
    "\n  mutation RemoveAccidentInsurance($id: Long!) {\n    removeAccidentInsurance(id: $id)\n  }\n": typeof types.RemoveAccidentInsuranceDocument,
    "\n  mutation RegisterPatientSubsidy($patientId: Long!, $input: PatientSubsidyInput!) {\n    registerPatientSubsidy(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n": typeof types.RegisterPatientSubsidyDocument,
    "\n  mutation UpdatePatientSubsidy($id: Long!, $input: PatientSubsidyInput!) {\n    updatePatientSubsidy(id: $id, input: $input) {\n      warnings\n    }\n  }\n": typeof types.UpdatePatientSubsidyDocument,
    "\n  mutation SaveCeilingAmount($patientId: Long!, $id: Long, $input: CeilingAmountInput!) {\n    saveCeilingAmount(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveCeilingAmountDocument,
    "\n  mutation SaveBurdenExemption($patientId: Long!, $id: Long, $input: BurdenExemptionInput!) {\n    saveBurdenExemption(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveBurdenExemptionDocument,
    "\n  mutation SaveCareInsurance($patientId: Long!, $id: Long, $input: CareInsuranceInput!) {\n    saveCareInsurance(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.SaveCareInsuranceDocument,
    "\n  query DefaultBurdenRate(\n    $patientId: Long!\n    $insuranceSystem: PatientHealthInsuranceInsuranceSystem!\n    $validFrom: Date!\n  ) {\n    defaultBurdenRate(patientId: $patientId, insuranceSystem: $insuranceSystem, validFrom: $validFrom)\n  }\n": typeof types.DefaultBurdenRateDocument,
    "\n  query PublicSubsidyChoices($on: Date!) {\n    publicSubsidies(on: $on) {\n      subsidy {\n        id\n        lawNumber\n        name\n      }\n    }\n  }\n": typeof types.PublicSubsidyChoicesDocument,
    "\n  query LaborOffices($name: String!) {\n    laborOffices(name: $name) {\n      code\n      bureauCode\n      name\n    }\n  }\n": typeof types.LaborOfficesDocument,
    "\n  query PatientCoverage($patientId: Long!) {\n    patientInsurances(patientId: $patientId) {\n      notices\n      healthInsurances {\n        isClaimable\n        warnings\n        insurance {\n          id\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          burdenRate\n          validFrom\n          validTo\n        }\n      }\n      accidentInsurances {\n        id\n        kind\n        accidentType\n        laborInsuranceNumber\n        injuredOn\n        businessName\n        businessAddress\n        laborOffice\n        memo\n      }\n    }\n    patientSubsidies(patientId: $patientId) {\n      warnings\n      subsidy {\n        name\n        lawNumber\n        isCeilingManaged\n      }\n      patientSubsidy {\n        id\n        publicSubsidyId\n        payerNumber\n        recipientNumber\n        incomeCategory\n        ceilingAmount\n        validFrom\n        validTo\n      }\n      otherInstitutionPayments {\n        id\n        amount\n        paidOn\n      }\n    }\n    patientLimits(patientId: $patientId) {\n      isBurdenZero\n      ceilingAmounts {\n        id\n        incomeCategory\n        isMultipleApplicable\n        isLongTerm\n        highCostCount\n        validFrom\n        validTo\n      }\n      burdenExemptions {\n        id\n        kind\n        validFrom\n        validTo\n      }\n      careInsurances {\n        id\n        careLevel\n        certificationStatus\n        validFrom\n        validTo\n      }\n    }\n    insuranceCombinations(patientId: $patientId) {\n      id\n      name\n    }\n  }\n": typeof types.PatientCoverageDocument,
    "\n  query Encounters($patientId: Long!, $today: Date!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      doctor {\n        id\n      }\n      ward {\n        name\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n        doctorId\n      }\n    }\n    patientSessions(patientId: $patientId, limit: 1) {\n      sessions {\n        session {\n          id\n        }\n      }\n    }\n  }\n": typeof types.EncountersDocument,
    "\n  fragment PatientBasics on Patient {\n    id\n    patientNumber\n    name\n    kana\n    formerName\n    birthDate\n    sex\n    postalCode\n    address\n    phoneNumber\n    note\n    isTest\n    diedAt\n  }\n": typeof types.PatientBasicsFragmentDoc,
    "\n  mutation RegisterPatient($input: PatientInput!) {\n    registerPatient(input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n": typeof types.RegisterPatientDocument,
    "\n  mutation UpdatePatient($id: Long!, $input: PatientInput!) {\n    updatePatient(id: $id, input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n": typeof types.UpdatePatientDocument,
    "\n  query NextPatientNumber {\n    nextPatientNumber\n  }\n": typeof types.NextPatientNumberDocument,
    "\n  query PatientChoices($search: String!) {\n    patients(search: $search, limit: 8) {\n      age\n      hasSameName\n      patient {\n        id\n        patientNumber\n        name\n        kana\n        sex\n        birthDate\n        address\n      }\n    }\n  }\n": typeof types.PatientChoicesDocument,
    "\n  query PatientCandidates($search: String!) {\n    patientCandidates(search: $search) {\n      total\n      rows {\n        lastVisitedOn\n        todayVisitPurposes\n        isInHospital\n        patient {\n          age\n          patient {\n            id\n            patientNumber\n            name\n            kana\n            sex\n          }\n        }\n      }\n    }\n  }\n": typeof types.PatientCandidatesDocument,
    "\n  query PatientList($category: PatientListCategory!, $search: String!, $doctorId: Long, $wardId: Long, $limit: Int!) {\n    patientList(category: $category, search: $search, doctorId: $doctorId, wardId: $wardId, limit: $limit) {\n      lastVisitedOn\n      patient {\n        age\n        hasSameName\n        alerts {\n          ...PatientAlerts\n        }\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n          note\n        }\n      }\n      hospitalization {\n        dayNumber\n        hospitalization {\n          status\n          admittedOn\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n        location {\n          bedPosition\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": typeof types.PatientListDocument,
    "\n  query PatientCounts($search: String!, $doctorId: Long, $wardId: Long) {\n    patientListCounts(search: $search, doctorId: $doctorId, wardId: $wardId) {\n      category\n      count\n    }\n  }\n": typeof types.PatientCountsDocument,
    "\n  query PriorStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        feeStartDate\n        priorDays\n      }\n    }\n    priorHospitalizations(patientId: $patientId) {\n      id\n      institutionName\n      institutionCode\n      admittedOn\n      dischargedOn\n      diseaseName\n      feeKind\n      source\n      isSpecialRelation\n      selectiveDays\n    }\n  }\n": typeof types.PriorStaysDocument,
    "\n  query StartDateProposal($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    proposeStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      basis\n      feeStartDate\n      priorDays\n      reason\n    }\n  }\n": typeof types.StartDateProposalDocument,
    "\n  mutation RegisterPriorStay($patientId: Long!, $input: PriorHospitalizationInput!) {\n    registerPriorHospitalization(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterPriorStayDocument,
    "\n  mutation UpdatePriorStay($id: Long!, $input: PriorHospitalizationInput!) {\n    updatePriorHospitalization(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdatePriorStayDocument,
    "\n  mutation RemovePriorStay($id: Long!) {\n    removePriorHospitalization(id: $id)\n  }\n": typeof types.RemovePriorStayDocument,
    "\n  mutation ConfirmStartDate($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    confirmStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmStartDateDocument,
    "\n  query InsuranceConfirmations($patientId: Long!) {\n    insuranceConfirmations(patientId: $patientId) {\n      id\n      targetKind\n      method\n      confirmedAt\n      confirmedBy\n    }\n  }\n": typeof types.InsuranceConfirmationsDocument,
    "\n  query PatientVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientSessions(patientId: $patientId, after: $after) {\n      hasMore\n      sessions {\n        hasRecord\n        session {\n          id\n          scheduledAt\n          status\n        }\n        visitPurpose {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": typeof types.PatientVisitsDocument,
    "\n  query MissingQualification($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        address\n        phoneNumber\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      canConfirmOrally\n      itemsToConfirm\n      registeredInsurances {\n        id\n        insuranceSystem\n        burdenRate\n        validFrom\n        validTo\n      }\n    }\n  }\n": typeof types.MissingQualificationDocument,
    "\n  mutation DeclareQualification($patientId: Long!, $input: QualificationDeclarationInput!) {\n    declareQualification(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": typeof types.DeclareQualificationDocument,
    "\n  mutation UpdateDeclaration($id: Long!, $input: QualificationDeclarationInput!) {\n    updateQualificationDeclaration(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateDeclarationDocument,
    "\n  fragment QualificationAnswer on QualificationResult {\n    message\n    check {\n      id\n      result\n      appliedAt\n    }\n    qualification {\n      name\n      kana\n      birthDate\n      sex\n      isUncommissioned\n    }\n    patient {\n      id\n      name\n      patientNumber\n    }\n    differences {\n      item\n      registered\n      fetched\n    }\n  }\n": typeof types.QualificationAnswerFragmentDoc,
    "\n  mutation PlaceCard($qualification: QualificationInput!) {\n    placeSimulatedCard(qualification: $qualification)\n  }\n": typeof types.PlaceCardDocument,
    "\n  mutation CheckByCard {\n    checkQualificationByCard {\n      ...QualificationAnswer\n    }\n  }\n": typeof types.CheckByCardDocument,
    "\n  mutation CheckByNumber($inquiry: QualificationInquiryInput!) {\n    checkQualificationByNumber(inquiry: $inquiry) {\n      ...QualificationAnswer\n    }\n  }\n": typeof types.CheckByNumberDocument,
    "\n  mutation LinkCheck($checkId: Long!, $patientId: Long!) {\n    linkQualificationCheck(checkId: $checkId, patientId: $patientId) {\n      ...QualificationAnswer\n    }\n  }\n": typeof types.LinkCheckDocument,
    "\n  mutation ApplyQualification($checkId: Long!) {\n    applyQualification(checkId: $checkId) {\n      id\n    }\n  }\n": typeof types.ApplyQualificationDocument,
    "\n  mutation RegisterSession($patientId: Long!, $input: SessionInput!) {\n    registerSession(patientId: $patientId, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n": typeof types.RegisterSessionDocument,
    "\n  mutation UpdateSession($id: Long!, $input: SessionInput!) {\n    updateSession(id: $id, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n": typeof types.UpdateSessionDocument,
    "\n  query SameDaySessions($on: Date!, $patientId: Long!) {\n    sessions(on: $on, patientId: $patientId) {\n      session {\n        id\n        status\n        scheduledAt\n      }\n      visitPurpose {\n        id\n        name\n      }\n    }\n  }\n": typeof types.SameDaySessionsDocument,
    "\n  mutation CancelSession($id: Long!) {\n    cancelSession(id: $id)\n  }\n": typeof types.CancelSessionDocument,
    "\n  query QualificationState($patientId: Long!, $yearMonth: String!) {\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      openDeclarations {\n        ...Declaration\n      }\n    }\n    unverifiedClaim(patientId: $patientId, yearMonth: $yearMonth) {\n      kind\n      insurerNumber\n      symbol\n      number\n      remarks\n      missingItems\n      insurance {\n        id\n      }\n    }\n  }\n\n  fragment Declaration on QualificationDeclaration {\n    id\n    isOral\n    content\n    insuranceKind\n    insurerName\n    employerName\n    address\n    phone\n    contactedOn\n    claimInsuranceId\n  }\n": typeof types.QualificationStateDocument,
    "\n  mutation ConfirmManually($patientId: Long!) {\n    confirmInsuranceManually(patientId: $patientId, targetKind: \"保険証\") {\n      id\n    }\n  }\n": typeof types.ConfirmManuallyDocument,
    "\n  query Sessions($on: Date!, $doctorId: Long) {\n    sessions(on: $on, doctorId: $doctorId) {\n      ...SessionRow\n    }\n  }\n\n  fragment SessionRow on SessionView {\n    session {\n      id\n      status\n      scheduledAt\n      patientMemo\n      countsAsVisitDay\n    }\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n      birthDate\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    visitPurpose {\n      id\n      name\n    }\n    doctor {\n      id\n      name\n    }\n    qualification {\n      insuranceConfirmedAt\n      hasOpenDeclaration\n      lastCheck {\n        checkedAt\n        method\n        result\n      }\n    }\n  }\n": typeof types.SessionsDocument,
    "\n  query CardOwner($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n": typeof types.CardOwnerDocument,
    "\n  mutation RegisterUnverified($patientId: Long!, $yearMonth: String!, $input: UnverifiedInsuranceInput!) {\n    registerUnverifiedInsurance(patientId: $patientId, yearMonth: $yearMonth, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterUnverifiedDocument,
    "\n  fragment DraftFields on AiDraftView {\n    notice\n    madeBy\n    draft {\n      id\n      kind\n      draft\n      transcript\n    }\n    vitals {\n      name\n      value\n    }\n  }\n": typeof types.DraftFieldsFragmentDoc,
    "\n  mutation UpdateAiDraft($id: Long!, $draft: String!, $vitals: [HeardVitalInput!]) {\n    updateAiDraft(id: $id, draft: $draft, vitals: $vitals) {\n      notice\n    }\n  }\n": typeof types.UpdateAiDraftDocument,
    "\n  mutation ConfirmAiDraft($id: Long!, $input: ConfirmDraftInput!) {\n    confirmAiDraft(id: $id, input: $input) {\n      confirmedBy\n    }\n  }\n": typeof types.ConfirmAiDraftDocument,
    "\n  mutation DiscardAiDraft($id: Long!) {\n    discardAiDraft(id: $id) {\n      notice\n    }\n  }\n": typeof types.DiscardAiDraftDocument,
    "\n  query RecordChoices {\n    clinicalDocumentTypes {\n      id\n      name\n    }\n    recordTemplates {\n      id\n      name\n      content\n      clinicalDocumentTypeId\n    }\n  }\n": typeof types.RecordChoicesDocument,
    "\n  mutation AddInpatientRecord($hospitalizationId: Long!, $input: InpatientRecordInput!) {\n    addInpatientRecord(hospitalizationId: $hospitalizationId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": typeof types.AddInpatientRecordDocument,
    "\n  mutation UpdateInpatientRecord($id: Long!, $input: InpatientRecordInput!) {\n    updateInpatientRecord(id: $id, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": typeof types.UpdateInpatientRecordDocument,
    "\n  query NursingPlans($patientId: Long!) {\n    nursingPlans(patientId: $patientId) {\n      plan {\n        id\n        plan\n        startedAt\n        endedAt\n        endReason\n      }\n      problem {\n        ...ProblemName\n      }\n    }\n  }\n\n  fragment ProblemName on NursingProblem {\n    id\n    largeItem\n    middleItem\n    smallItem\n  }\n": typeof types.NursingPlansDocument,
    "\n  query NursingProblems {\n    nursingProblems {\n      ...ProblemName\n      template\n    }\n  }\n": typeof types.NursingProblemsDocument,
    "\n  mutation RegisterNursingPlan($patientId: Long!, $input: NursingPlanInput!) {\n    registerNursingPlan(patientId: $patientId, input: $input) {\n      plan {\n        id\n      }\n    }\n  }\n": typeof types.RegisterNursingPlanDocument,
    "\n  mutation UpdateNursingPlan($id: Long!, $plan: String!) {\n    updateNursingPlan(id: $id, plan: $plan) {\n      plan {\n        id\n      }\n    }\n  }\n": typeof types.UpdateNursingPlanDocument,
    "\n  mutation EndNursingPlan($id: Long!, $endedAt: DateTime!, $reason: String!) {\n    endNursingPlan(id: $id, endedAt: $endedAt, reason: $reason) {\n      plan {\n        id\n      }\n    }\n  }\n": typeof types.EndNursingPlanDocument,
    "\n  query InpatientRecords($hospitalizationId: Long!) {\n    inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {\n      aiConfirmedBy\n      author {\n        name\n      }\n      type {\n        id\n        name\n      }\n      record {\n        ...RecordDocument\n        format\n        hospitalizationId\n      }\n    }\n  }\n": typeof types.InpatientRecordsDocument,
    "\n  query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {\n    outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {\n      record {\n        ...RecordDocument\n      }\n    }\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n": typeof types.OutpatientRecordsDocument,
    "\n  mutation DraftFromRecording($patientId: Long!, $kind: AiDraftKind!, $keys: [String!]!) {\n    draftFromRecording(patientId: $patientId, kind: $kind, recordingKeys: $keys) {\n      ...DraftFields\n    }\n  }\n": typeof types.DraftFromRecordingDocument,
    "\n  mutation DeleteInpatientRecord($id: Long!) {\n    deleteInpatientRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n": typeof types.DeleteInpatientRecordDocument,
    "\n  mutation ReopenNursingPlan($id: Long!) {\n    reopenNursingPlan(id: $id) {\n      plan {\n        id\n      }\n    }\n  }\n": typeof types.ReopenNursingPlanDocument,
    "\n  mutation DeleteRehabilitationRecord($id: Long!) {\n    deleteRehabilitationRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n": typeof types.DeleteRehabilitationRecordDocument,
    "\n  query RehabilitationProgress($orderId: Long!) {\n    rehabilitationProgress(orderId: $orderId) {\n      order {\n        order {\n          id\n        }\n      }\n      remainingDays\n      earlyAdditionRemainingDays\n      records {\n        notice\n        therapistName\n        procedure {\n          name\n        }\n        record {\n          id\n          startedAt\n          endedAt\n          units\n          content\n          isDeleted\n        }\n      }\n    }\n  }\n": typeof types.RehabilitationProgressDocument,
    "\n  mutation RecordRehabilitation($orderId: Long!, $input: RehabilitationRecordInput!) {\n    recordRehabilitation(orderId: $orderId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": typeof types.RecordRehabilitationDocument,
    "\n  query DocumentRevisions($documentId: Long!) {\n    documentRevisions(clinicalDocumentId: $documentId) {\n      editedBy {\n        name\n      }\n      revision {\n        id\n        content\n        editedAt\n      }\n    }\n  }\n": typeof types.DocumentRevisionsDocument,
    "\n  mutation DraftSummary($patientId: Long!, $kind: AiDraftKind!, $from: Date!, $to: Date!) {\n    draftSummary(patientId: $patientId, kind: $kind, from: $from, to: $to) {\n      ...DraftFields\n    }\n  }\n": typeof types.DraftSummaryDocument,
    "\n  mutation AcceptOrders($ids: [Long!]!) {\n    acceptOrders(ids: $ids) {\n      doctorName\n    }\n  }\n": typeof types.AcceptOrdersDocument,
    "\n  mutation ApproveAll($orderIds: [Long!]!, $confirmationRequestIds: [Long!]!) {\n    approveAll(orderIds: $orderIds, confirmationRequestIds: $confirmationRequestIds) {\n      orders\n      confirmations\n    }\n  }\n": typeof types.ApproveAllDocument,
    "\n  mutation DiscardChange($id: Long!) {\n    decideConfirmation(id: $id, isApproved: false) {\n      id\n    }\n  }\n": typeof types.DiscardChangeDocument,
    "\n  query InjectionLabelPreview($patientId: Long!, $date: Date!) {\n    labelPreview(kind: \"注射ラベル\", patientId: $patientId, date: $date) {\n      isAlreadyPrinted\n      task {\n        task {\n          id\n        }\n      }\n    }\n  }\n": typeof types.InjectionLabelPreviewDocument,
    "\n  mutation PrintInjectionLabels($patientId: Long!, $date: Date!, $taskIds: [Long!]!) {\n    printLabels(kind: \"注射ラベル\", patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        id\n        code\n      }\n      patient {\n        ...RequestPatient\n      }\n      task {\n        wardName\n        roomName\n        task {\n          ...TaskFields\n        }\n        rp {\n          ...RpFields\n        }\n      }\n    }\n  }\n": typeof types.PrintInjectionLabelsDocument,
    "\n  mutation RequestOrderCorrection($id: Long!, $reason: String!) {\n    requestOrderCorrection(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n": typeof types.RequestOrderCorrectionDocument,
    "\n  mutation RequestOrderRevision($id: Long!, $reason: String!) {\n    requestOrderRevision(orderId: $id, reason: $reason) {\n      wardName\n    }\n  }\n": typeof types.RequestOrderRevisionDocument,
    "\n  mutation ReceiveAtDepartment($orderId: Long!) {\n    receiveAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n": typeof types.ReceiveAtDepartmentDocument,
    "\n  mutation PerformAtDepartment($orderId: Long!) {\n    performAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n": typeof types.PerformAtDepartmentDocument,
    "\n  mutation CancelDepartmentReception($orderId: Long!, $reason: String) {\n    cancelDepartmentReception(orderId: $orderId, reason: $reason) {\n      wardName\n    }\n  }\n": typeof types.CancelDepartmentReceptionDocument,
    "\n  fragment RequestPatient on Patient {\n    id\n    patientNumber\n    name\n  }\n": typeof types.RequestPatientFragmentDoc,
    "\n  fragment DepartmentOrderFields on DepartmentOrderView {\n    wardName\n    roomName\n    receivedByName\n    performedByName\n    patient {\n      ...RequestPatient\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    reception {\n      status\n      receivedAt\n      performedAt\n    }\n    order {\n      ...OrderFields\n    }\n  }\n": typeof types.DepartmentOrderFieldsFragmentDoc,
    "\n  query Requests($date: Date!) {\n    orderRequests(statuses: [\"未承認\", \"取消未承認\", \"未受諾\", \"準備中\", \"取消済\"]) {\n      wardName\n      roomName\n      changes\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      request {\n        ...OrderFields\n      }\n      previous {\n        ...OrderFields\n      }\n    }\n    confirmationRequests(status: \"未確認\") {\n      id\n      doctorId\n      requestedByName\n      editedAt\n      scope\n      currentContent\n      previousContent\n      diseaseName\n      diseaseStartDate\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n    }\n    laboratory: departmentOrders(department: \"検査\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    radiology: departmentOrders(department: \"放射\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    accidentCertificatesToConfirm {\n      patient {\n        ...RequestPatient\n      }\n      accident {\n        id\n        accidentDate\n      }\n      certificate {\n        certificate {\n          id\n          doctorId\n          periodStart\n          periodEnd\n          course\n        }\n      }\n    }\n    scheduledTasks(from: $date) {\n      status\n      performerName\n      wardName\n      roomName\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      order {\n        doctorId\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n    }\n  }\n": typeof types.RequestsDocument,
    "\n  query WorkCounts($statuses: [OrderStatus!], $kinds: [OrderKind!], $doctorId: Long, $isDoctor: Boolean!) {\n    orderRequests(statuses: $statuses, kinds: $kinds, doctorId: $doctorId) {\n      request {\n        order {\n          id\n          status\n        }\n      }\n    }\n    confirmationRequests(doctorId: $doctorId, status: \"未確認\") @include(if: $isDoctor) {\n      currentContent\n      diseaseName\n    }\n    accidentCertificatesToConfirm @include(if: $isDoctor) {\n      certificate {\n        certificate {\n          id\n        }\n      }\n    }\n  }\n": typeof types.WorkCountsDocument,
    "\n  query AccidentFeeItems {\n    accidentFeeItems(includesAll: true) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n      statementColumn\n      usesTechnicalRate\n      categoryCode\n      replacesSectionCode\n      maxDays\n      maxTimes\n      basis\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AccidentFeeItemsDocument,
    "\n  mutation RegisterAccidentFeeItem($input: AccidentFeeItemInput!) {\n    registerAccidentFeeItem(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterAccidentFeeItemDocument,
    "\n  mutation ChangeAccidentFeeItem($id: Long!, $effectiveFrom: Date!, $input: AccidentFeeItemInput!) {\n    changeAccidentFeeItem(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeAccidentFeeItemDocument,
    "\n  mutation EndAccidentFeeItem($id: Long!, $lastDay: Date!) {\n    endAccidentFeeItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndAccidentFeeItemDocument,
    "\n  query AutoLiabilityStandards {\n    autoLiabilityStandards {\n      standard {\n        id\n        method\n        technicalUnitPrice\n        medicineUnitPrice\n        technicalRatePercent\n        certificateServiceId\n        statementServiceId\n        residualCertificateServiceId\n        validFrom\n        validTo\n      }\n      certificateService {\n        name\n        priceWithTax\n      }\n      statementService {\n        name\n        priceWithTax\n      }\n      residualCertificateService {\n        name\n        priceWithTax\n      }\n      exceptions {\n        code\n        name\n        itemClass {\n          id\n          medicalProcedureMasterId\n          equipmentMasterId\n          sectionCode\n          statementColumn\n          note\n        }\n      }\n      registeredByName\n    }\n  }\n": typeof types.AutoLiabilityStandardsDocument,
    "\n  query DocumentFees($on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      category\n      priceWithTax\n    }\n  }\n": typeof types.DocumentFeesDocument,
    "\n  query VerifyAutoLiabilityStandard($input: AutoLiabilityStandardInput!) {\n    verifyAutoLiabilityStandard(input: $input) {\n      number\n      description\n      isMatched\n      actual {\n        technical\n        medicine\n        examination\n        other\n        total\n      }\n      expected {\n        total\n      }\n      withStandard {\n        total\n      }\n    }\n  }\n": typeof types.VerifyAutoLiabilityStandardDocument,
    "\n  mutation RegisterAutoLiabilityStandard($effectiveFrom: Date!, $input: AutoLiabilityStandardInput!) {\n    registerAutoLiabilityStandard(effectiveFrom: $effectiveFrom, input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n": typeof types.RegisterAutoLiabilityStandardDocument,
    "\n  mutation SetStatementColumnExceptions($standardId: Long!, $exceptions: [StatementColumnExceptionInput!]!) {\n    setStatementColumnExceptions(standardId: $standardId, exceptions: $exceptions) {\n      standard {\n        id\n      }\n    }\n  }\n": typeof types.SetStatementColumnExceptionsDocument,
    "\n  query CalculationRulePage(\n    $revisionId: Long!\n    $page: Int!\n    $size: Int!\n    $keyword: String\n    $ruleType: CalculationRuleRuleType\n  ) {\n    calculationRulePage(\n      scoreTableRevisionId: $revisionId\n      page: $page\n      size: $size\n      keyword: $keyword\n      ruleType: $ruleType\n    ) {\n      total\n      rows {\n        rule {\n          id\n          ruleType\n          requirement\n          unit\n          maxCount\n          countScope\n          startPoint\n          maxDays\n          ratePercent\n          ageFrom\n          ageTo\n          timeCondition\n          referenceDate\n          needsRecord\n          needsDocument\n          note\n          source\n        }\n        procedure {\n          code\n          name\n        }\n        relatedProcedure {\n          code\n          name\n        }\n      }\n    }\n  }\n": typeof types.CalculationRulePageDocument,
    "\n  query RuleFields($ruleType: CalculationRuleRuleType!) {\n    ruleFields(ruleType: $ruleType) {\n      name\n      isRequired\n      meaning\n    }\n  }\n": typeof types.RuleFieldsDocument,
    "\n  mutation RegisterCalculationRule($input: CalculationRuleInput!) {\n    registerCalculationRule(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterCalculationRuleDocument,
    "\n  mutation UpdateCalculationRule($id: Long!, $input: CalculationRuleInput!) {\n    updateCalculationRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateCalculationRuleDocument,
    "\n  mutation DeleteCalculationRule($id: Long!) {\n    deleteCalculationRule(ruleId: $id)\n  }\n": typeof types.DeleteCalculationRuleDocument,
    "\n  mutation CopyCalculationRules($from: Long!, $to: Long!) {\n    copyCalculationRules(fromRevisionId: $from, toRevisionId: $to) {\n      copied\n      copiedOrderCosts\n      abolished {\n        ruleType\n        medicalProcedureMasterId\n        source\n      }\n      abolishedOrderCosts {\n        source\n      }\n    }\n  }\n": typeof types.CopyCalculationRulesDocument,
    "\n  query ChargedMedicines($on: Date!) {\n    chargeStandards(on: $on) {\n      otcSimilarMedicines {\n        id\n        medicineMasterId\n        quarterPrice\n        insuredPrice\n        isExemptForPregnancy\n        isExemptForLactation\n        longTermCondition\n        effectiveFrom\n        effectiveTo\n      }\n      otcExemptIndications {\n        id\n        otcSimilarMedicineId\n        indication\n      }\n      longListedMedicines {\n        id\n        medicineMasterId\n        highestGenericPrice\n        halfDifference\n        insuredPrice\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": typeof types.ChargedMedicinesDocument,
    "\n  mutation UpdateOtcSimilarMedicines(\n    $effectiveFrom: Date!\n    $rows: [OtcSimilarMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateOtcSimilarMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n": typeof types.UpdateOtcSimilarMedicinesDocument,
    "\n  mutation UpdateLongListedMedicines(\n    $effectiveFrom: Date!\n    $rows: [LongListedMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateLongListedMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n": typeof types.UpdateLongListedMedicinesDocument,
    "\n  mutation RegisterOtcExemptIndications($id: Long!, $indications: [OtcExemptIndicationInput!]!) {\n    registerOtcExemptIndications(otcSimilarMedicineId: $id, indications: $indications) {\n      id\n    }\n  }\n": typeof types.RegisterOtcExemptIndicationsDocument,
    "\n  query ProcedureName($code: String!, $date: Date!) {\n    procedureOn(code: $code, date: $date) {\n      name\n    }\n  }\n": typeof types.ProcedureNameDocument,
    "\n  query MedicineName($code: String!, $date: Date!) {\n    medicineOn(code: $code, date: $date) {\n      name\n    }\n  }\n": typeof types.MedicineNameDocument,
    "\n  query ChargeStandards($on: Date!) {\n    chargeStandards(on: $on) {\n      copaymentLimits {\n        id\n        ageGroup\n        incomeCategory\n        baseAmount\n        baseMedicalCost\n        multipleAmount\n        outpatientAmount\n        outpatientAnnualAmount\n        annualAmount\n        effectiveFrom\n        effectiveTo\n      }\n      mealFees {\n        id\n        kind\n        incomeCategory\n        amount\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": typeof types.ChargeStandardsDocument,
    "\n  mutation UpdateCopaymentLimits($effectiveFrom: Date!, $rows: [CopaymentLimitInput!]!, $abolished: [String!]!) {\n    updateCopaymentLimits(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n": typeof types.UpdateCopaymentLimitsDocument,
    "\n  mutation UpdateMealFees($effectiveFrom: Date!, $rows: [MealFeeInput!]!, $abolished: [String!]!) {\n    updateMealFees(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n": typeof types.UpdateMealFeesDocument,
    "\n  query HospitalSettings {\n    hospitalSettings {\n      medicalInstitution {\n        name\n        institutionCode\n        address\n        phoneNumber\n        accidentInsuranceCode\n        administratorName\n        annualAmbulanceCount\n        isRefillEnabled\n        isTaxExempt\n        taxExemptFrom\n        outpatientDocuments\n        overdueAfterMinutes\n        skipsZeroInvoice\n        hintStartedOn\n      }\n      wards {\n        ward {\n          id\n          name\n          wardType\n          isCommunityCare\n          isDpc\n          validFrom\n          validTo\n        }\n        rooms {\n          id\n          name\n          bedCount\n          areaPerBed\n          roomCharge\n          memo\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n": typeof types.HospitalSettingsDocument,
    "\n  mutation UpdateMedicalInstitution($input: MedicalInstitutionInput!) {\n    updateMedicalInstitution(input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateMedicalInstitutionDocument,
    "\n  mutation RegisterWard($input: WardInput!) {\n    registerWard(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterWardDocument,
    "\n  mutation ChangeWard($id: Long!, $effectiveFrom: Date!, $input: WardInput!) {\n    changeWard(wardId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeWardDocument,
    "\n  mutation EndWard($id: Long!, $lastDay: Date!) {\n    endWard(wardId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndWardDocument,
    "\n  mutation RegisterRoom($wardId: Long!, $input: RoomInput!) {\n    registerRoom(wardId: $wardId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterRoomDocument,
    "\n  mutation ChangeRoom($id: Long!, $effectiveFrom: Date!, $input: RoomInput!) {\n    changeRoom(roomId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeRoomDocument,
    "\n  mutation EndRoom($id: Long!, $lastDay: Date!) {\n    endRoom(roomId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndRoomDocument,
    "\n  query AllDepartments {\n    departments(includesAll: true) {\n      id\n      name\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllDepartmentsDocument,
    "\n  mutation RegisterDepartment($input: DepartmentInput!) {\n    registerDepartment(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterDepartmentDocument,
    "\n  mutation ChangeDepartment($id: Long!, $effectiveFrom: Date!, $input: DepartmentInput!) {\n    changeDepartment(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeDepartmentDocument,
    "\n  mutation EndDepartment($id: Long!, $lastDay: Date!) {\n    endDepartment(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndDepartmentDocument,
    "\n  mutation ImportDepartments($csv: String!, $isCheckOnly: Boolean!) {\n    importDepartments(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportDepartmentsDocument,
    "\n  query AllVisitPurposes {\n    visitPurposes(includesAll: true) {\n      id\n      name\n      sortOrder\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllVisitPurposesDocument,
    "\n  mutation RegisterVisitPurpose($input: VisitPurposeInput!) {\n    registerVisitPurpose(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterVisitPurposeDocument,
    "\n  mutation ChangeVisitPurpose($id: Long!, $effectiveFrom: Date!, $input: VisitPurposeInput!) {\n    changeVisitPurpose(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeVisitPurposeDocument,
    "\n  mutation EndVisitPurpose($id: Long!, $lastDay: Date!) {\n    endVisitPurpose(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndVisitPurposeDocument,
    "\n  mutation ImportVisitPurposes($csv: String!, $isCheckOnly: Boolean!) {\n    importVisitPurposes(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportVisitPurposesDocument,
    "\n  query AllPaymentMethods {\n    paymentMethods(includesAll: true) {\n      id\n      name\n      sortOrder\n      isDefaultOutpatient\n      isDefaultInpatient\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllPaymentMethodsDocument,
    "\n  mutation RegisterPaymentMethod($input: PaymentMethodInput!) {\n    registerPaymentMethod(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterPaymentMethodDocument,
    "\n  mutation ChangePaymentMethod($id: Long!, $effectiveFrom: Date!, $input: PaymentMethodInput!) {\n    changePaymentMethod(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangePaymentMethodDocument,
    "\n  mutation EndPaymentMethod($id: Long!, $lastDay: Date!) {\n    endPaymentMethod(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndPaymentMethodDocument,
    "\n  mutation ImportPaymentMethods($csv: String!, $isCheckOnly: Boolean!) {\n    importPaymentMethods(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportPaymentMethodsDocument,
    "\n  query AllNonInsuredServices {\n    nonInsuredServices(includesAll: true) {\n      id\n      name\n      category\n      selectiveKind\n      needsConsent\n      isPosted\n      priceWithTax\n      taxRate\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllNonInsuredServicesDocument,
    "\n  mutation RegisterNonInsuredService($input: NonInsuredServiceInput!) {\n    registerNonInsuredService(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterNonInsuredServiceDocument,
    "\n  mutation ChangeNonInsuredService($id: Long!, $effectiveFrom: Date!, $input: NonInsuredServiceInput!) {\n    changeNonInsuredService(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeNonInsuredServiceDocument,
    "\n  mutation EndNonInsuredService($id: Long!, $lastDay: Date!) {\n    endNonInsuredService(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndNonInsuredServiceDocument,
    "\n  mutation ImportNonInsuredServices($csv: String!, $isCheckOnly: Boolean!) {\n    importNonInsuredServices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportNonInsuredServicesDocument,
    "\n  query AllDosageUsages {\n    dosageUsages(includesAll: true) {\n      id\n      name\n      isAsNeeded\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllDosageUsagesDocument,
    "\n  mutation RegisterDosageUsage($input: DosageUsageInput!) {\n    registerDosageUsage(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterDosageUsageDocument,
    "\n  mutation ChangeDosageUsage($id: Long!, $effectiveFrom: Date!, $input: DosageUsageInput!) {\n    changeDosageUsage(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeDosageUsageDocument,
    "\n  mutation EndDosageUsage($id: Long!, $lastDay: Date!) {\n    endDosageUsage(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndDosageUsageDocument,
    "\n  mutation ImportDosageUsages($csv: String!, $isCheckOnly: Boolean!) {\n    importDosageUsages(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportDosageUsagesDocument,
    "\n  query AllLabTests {\n    labTests(includesAll: true) {\n      id\n      name\n      formalName\n      kana\n      jlac10Code\n      testCode\n      parentTestId\n      medicalProcedureMasterId\n      isOrderable\n      isClaimable\n      isExternal\n      laboratoryName\n      resultCategory\n      sortOrder\n      unit\n      decimalPlaces\n      maleLowerLimit\n      maleUpperLimit\n      femaleLowerLimit\n      femaleUpperLimit\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllLabTestsDocument,
    "\n  mutation RegisterLabTest($input: LabTestInput!) {\n    registerLabTest(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterLabTestDocument,
    "\n  mutation ChangeLabTest($id: Long!, $effectiveFrom: Date!, $input: LabTestInput!) {\n    changeLabTest(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeLabTestDocument,
    "\n  mutation EndLabTest($id: Long!, $lastDay: Date!) {\n    endLabTest(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndLabTestDocument,
    "\n  query AllLabTestGroups {\n    labTestGroups {\n      group {\n        id\n        name\n      }\n      labTests {\n        id\n        name\n      }\n    }\n  }\n": typeof types.AllLabTestGroupsDocument,
    "\n  mutation RegisterLabTestGroup($name: String!, $labTestIds: [Long!]!) {\n    registerLabTestGroup(name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n": typeof types.RegisterLabTestGroupDocument,
    "\n  mutation UpdateLabTestGroup($id: Long!, $name: String!, $labTestIds: [Long!]!) {\n    updateLabTestGroup(id: $id, name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n": typeof types.UpdateLabTestGroupDocument,
    "\n  query AdoptedMedicines {\n    facilityMedicines(includesAll: true) {\n      isUsable\n      facilityMedicine {\n        id\n        name\n        kana\n        searchKeyword\n        dosageForms\n        unit\n        bloodKind\n        bloodUnitsPerBag\n        bloodVolumeMl\n        bloodSourceVolumeMl\n        validFrom\n        validTo\n      }\n      medicine {\n        code\n        name\n        price\n        unit\n      }\n    }\n  }\n": typeof types.AdoptedMedicinesDocument,
    "\n  mutation RegisterFacilityMedicine($input: FacilityMedicineInput!) {\n    registerFacilityMedicine(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterFacilityMedicineDocument,
    "\n  mutation ChangeFacilityMedicine($id: Long!, $effectiveFrom: Date!, $input: FacilityMedicineInput!) {\n    changeFacilityMedicine(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeFacilityMedicineDocument,
    "\n  mutation EndFacilityMedicine($id: Long!, $lastDay: Date!) {\n    endFacilityMedicine(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndFacilityMedicineDocument,
    "\n  mutation ImportFacilityMedicines($csv: String!, $isCheckOnly: Boolean!) {\n    importFacilityMedicines(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportFacilityMedicinesDocument,
    "\n  query PreviewNationalMasters($files: NationalMasterFilesInput!) {\n    previewNationalMasters(files: $files) {\n      problems\n      differences {\n        master\n        code\n        change\n        before\n        after\n      }\n    }\n  }\n": typeof types.PreviewNationalMastersDocument,
    "\n  mutation ImportNationalMasters($files: NationalMasterFilesInput!) {\n    importNationalMasters(files: $files) {\n      id\n    }\n  }\n": typeof types.ImportNationalMastersDocument,
    "\n  mutation ImportDpcMasters($files: DpcFilesInput!) {\n    importDpcMasters(files: $files) {\n      classifications\n      definitions\n      codingChecks\n    }\n  }\n": typeof types.ImportDpcMastersDocument,
    "\n  query ProcedureNames($ids: [Long!]!) {\n    medicalProcedures(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n": typeof types.ProcedureNamesDocument,
    "\n  query MedicineNames($ids: [Long!]!) {\n    medicines(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n": typeof types.MedicineNamesDocument,
    "\n  query CommentNames($ids: [Long!]!) {\n    comments(ids: $ids) {\n      id\n      code\n      name: text\n    }\n  }\n": typeof types.CommentNamesDocument,
    "\n  query VerifyRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    verifyRevision(revisionId: $id, examples: $examples) {\n      examples\n      differences {\n        source\n        item\n        expected\n        actual\n        basis\n      }\n    }\n  }\n": typeof types.VerifyRevisionDocument,
    "\n  mutation ConfirmRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    confirmRevision(revisionId: $id, examples: $examples) {\n      revision {\n        id\n      }\n    }\n  }\n": typeof types.ConfirmRevisionDocument,
    "\n  query AccountingsToRecalculate($id: Long!) {\n    accountingsToRecalculate(revisionId: $id) {\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      yearMonth\n    }\n  }\n": typeof types.AccountingsToRecalculateDocument,
    "\n  query HospitalCoefficient($on: Date!) {\n    dpcHospitalCoefficient(on: $on) {\n      total\n      coefficient {\n        basic\n        function1\n        function2\n        emergency\n        transition\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": typeof types.HospitalCoefficientDocument,
    "\n  mutation RegisterDpcHospitalCoefficient($effectiveFrom: Date!, $input: CoefficientInput!) {\n    registerDpcHospitalCoefficient(effectiveFrom: $effectiveFrom, input: $input) {\n      total\n    }\n  }\n": typeof types.RegisterDpcHospitalCoefficientDocument,
    "\n  query AllOrderCostRules($revisionId: Long!) {\n    orderCostRules(scoreTableRevisionId: $revisionId) {\n      id\n      orderKind\n      requirement\n      role\n      quantityBasis\n      medicalProcedureMasterId\n      commentMasterId\n      source\n    }\n  }\n": typeof types.AllOrderCostRulesDocument,
    "\n  query OrderCostConditions($kind: OrderCostRuleOrderKind!) {\n    orderCostConditions(orderKind: $kind) {\n      name\n      values\n    }\n  }\n": typeof types.OrderCostConditionsDocument,
    "\n  mutation RegisterOrderCostRule($input: OrderCostRuleInput!) {\n    registerOrderCostRule(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterOrderCostRuleDocument,
    "\n  mutation UpdateOrderCostRule($id: Long!, $input: OrderCostRuleInput!) {\n    updateOrderCostRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateOrderCostRuleDocument,
    "\n  mutation DeleteOrderCostRule($id: Long!) {\n    deleteOrderCostRule(ruleId: $id)\n  }\n": typeof types.DeleteOrderCostRuleDocument,
    "\n  query AllMealItems {\n    mealItems(includesAll: true) {\n      id\n      category\n      name\n      isNone\n      isSpecialDiet\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllMealItemsDocument,
    "\n  mutation RegisterMealItem($input: MealItemInput!) {\n    registerMealItem(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterMealItemDocument,
    "\n  mutation UpdateMealItem($id: Long!, $input: MealItemChangeInput!) {\n    updateMealItem(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateMealItemDocument,
    "\n  mutation EndMealItem($id: Long!, $lastDay: Date!) {\n    endMealItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndMealItemDocument,
    "\n  mutation ImportMealItems($csv: String!, $isCheckOnly: Boolean!) {\n    importMealItems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportMealItemsDocument,
    "\n  query AllImagingDevices {\n    imagingDevices(includesAll: true) {\n      id\n      name\n      method\n      performance\n      facilityNotation\n      isDigital\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllImagingDevicesDocument,
    "\n  mutation RegisterImagingDevice($input: ImagingDeviceInput!) {\n    registerImagingDevice(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterImagingDeviceDocument,
    "\n  mutation ChangeImagingDevice($id: Long!, $effectiveFrom: Date!, $input: ImagingDeviceInput!) {\n    changeImagingDevice(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeImagingDeviceDocument,
    "\n  mutation EndImagingDevice($id: Long!, $lastDay: Date!) {\n    endImagingDevice(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndImagingDeviceDocument,
    "\n  mutation ImportImagingDevices($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingDevices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportImagingDevicesDocument,
    "\n  query ImagingPerformances($method: ImagingDeviceMethod!) {\n    imagingPerformances(method: $method)\n  }\n": typeof types.ImagingPerformancesDocument,
    "\n  query AllImagingOptions {\n    imagingOptions(includesAll: true) {\n      id\n      kind\n      method\n      name\n      diagnosisClass\n      partGroup\n      hasLaterality\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": typeof types.AllImagingOptionsDocument,
    "\n  mutation RegisterImagingOption($input: ImagingOptionInput!) {\n    registerImagingOption(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterImagingOptionDocument,
    "\n  mutation ChangeImagingOption($id: Long!, $effectiveFrom: Date!, $input: ImagingOptionInput!) {\n    changeImagingOption(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": typeof types.ChangeImagingOptionDocument,
    "\n  mutation EndImagingOption($id: Long!, $lastDay: Date!) {\n    endImagingOption(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndImagingOptionDocument,
    "\n  mutation ImportImagingOptions($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingOptions(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportImagingOptionsDocument,
    "\n  query AllPublicSubsidies {\n    publicSubsidies {\n      subsidy {\n        id\n        lawNumber\n        name\n        issuer\n        regionCode\n        appliesToOutpatient\n        appliesToInpatient\n        mealSubsidy\n        isCeilingManaged\n        isRefundLater\n        showsOnReceipt\n        validFrom\n        validTo\n      }\n      burdenRules {\n        scope\n        incomeCategory\n        calculationType\n        burdenRate\n        burdenNumerator\n        burdenDenominator\n        timeCondition\n        counterRounding\n        claimRounding\n        dailyLimit\n        monthlyLimit\n        monthlyDaysLimit\n        benefitLimit\n      }\n    }\n  }\n": typeof types.AllPublicSubsidiesDocument,
    "\n  mutation RegisterPublicSubsidy($input: PublicSubsidyInput!) {\n    registerPublicSubsidy(input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n": typeof types.RegisterPublicSubsidyDocument,
    "\n  mutation RevisePublicSubsidy($id: Long!, $input: PublicSubsidyInput!) {\n    revisePublicSubsidy(publicSubsidyId: $id, input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n": typeof types.RevisePublicSubsidyDocument,
    "\n  query DocumentTypeSettings {\n    clinicalDocumentTypes {\n      id\n      name\n      isFixed\n      sortOrder\n    }\n  }\n": typeof types.DocumentTypeSettingsDocument,
    "\n  mutation AddClinicalDocumentType($name: String!, $sortOrder: Int!) {\n    addClinicalDocumentType(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": typeof types.AddClinicalDocumentTypeDocument,
    "\n  mutation UpdateClinicalDocumentType($id: Long!, $name: String!, $sortOrder: Int!) {\n    updateClinicalDocumentType(id: $id, name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": typeof types.UpdateClinicalDocumentTypeDocument,
    "\n  mutation DeleteClinicalDocumentType($id: Long!) {\n    deleteClinicalDocumentType(id: $id)\n  }\n": typeof types.DeleteClinicalDocumentTypeDocument,
    "\n  query AllMeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n        sortOrder\n      }\n      items {\n        item {\n          id\n          name\n          section\n          description\n          inputType\n          unit\n          decimalPlaces\n          aggregateMethod\n          isRequired\n          isVisibleByDefault\n          abolishedOn\n        }\n        options {\n          label\n          score\n        }\n        normalRanges {\n          ageGroup\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n": typeof types.AllMeasurementCategoriesDocument,
    "\n  mutation RegisterMeasurementCategory($name: String!, $sortOrder: Int!) {\n    registerMeasurementCategory(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": typeof types.RegisterMeasurementCategoryDocument,
    "\n  mutation RegisterMeasurementItem($categoryId: Long!, $input: MeasurementItemInput!) {\n    registerMeasurementItem(measurementCategoryId: $categoryId, input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterMeasurementItemDocument,
    "\n  mutation UpdateMeasurementItem($id: Long!, $input: MeasurementItemChangeInput!) {\n    updateMeasurementItem(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateMeasurementItemDocument,
    "\n  mutation AbolishMeasurementItem($id: Long!) {\n    abolishMeasurementItem(id: $id) {\n      id\n    }\n  }\n": typeof types.AbolishMeasurementItemDocument,
    "\n  mutation ChangeNormalRanges($id: Long!, $effectiveFrom: Date!, $ranges: [NormalRangeInput!]!) {\n    changeNormalRanges(measurementItemId: $id, effectiveFrom: $effectiveFrom, ranges: $ranges) {\n      id\n    }\n  }\n": typeof types.ChangeNormalRangesDocument,
    "\n  query NursingProblemSettings {\n    nursingProblems {\n      id\n      largeItem\n      middleItem\n      smallItem\n      template\n    }\n  }\n": typeof types.NursingProblemSettingsDocument,
    "\n  mutation RegisterNursingProblem($input: NursingProblemInput!) {\n    registerNursingProblem(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterNursingProblemDocument,
    "\n  mutation UpdateNursingProblem($id: Long!, $input: NursingProblemInput!) {\n    updateNursingProblem(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateNursingProblemDocument,
    "\n  mutation RemoveNursingProblem($id: Long!) {\n    removeNursingProblem(id: $id)\n  }\n": typeof types.RemoveNursingProblemDocument,
    "\n  mutation ImportNursingProblems($csv: String!, $isCheckOnly: Boolean!) {\n    importNursingProblems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": typeof types.ImportNursingProblemsDocument,
    "\n  query FolderSettings {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n": typeof types.FolderSettingsDocument,
    "\n  mutation RegisterPatientFileFolder($name: String!) {\n    registerPatientFileFolder(name: $name) {\n      id\n    }\n  }\n": typeof types.RegisterPatientFileFolderDocument,
    "\n  mutation RenamePatientFileFolder($id: Long!, $name: String!) {\n    renamePatientFileFolder(id: $id, name: $name) {\n      id\n    }\n  }\n": typeof types.RenamePatientFileFolderDocument,
    "\n  mutation RemovePatientFileFolder($id: Long!) {\n    removePatientFileFolder(id: $id)\n  }\n": typeof types.RemovePatientFileFolderDocument,
    "\n  query AllFacilityCriteria {\n    facilityCriteria {\n      id\n      notation\n      name\n      formula\n      exclusion\n      periodType\n      threshold\n      comparison\n      toleranceMonths\n      formNumber\n      rounding\n      effectiveFrom\n      effectiveTo\n    }\n  }\n": typeof types.AllFacilityCriteriaDocument,
    "\n  mutation RegisterFacilityCriterion($input: FacilityCriterionInput!) {\n    registerFacilityCriterion(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterFacilityCriterionDocument,
    "\n  mutation EndFacilityCriterion($id: Long!, $lastDay: Date!) {\n    endFacilityCriterion(id: $id, effectiveTo: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndFacilityCriterionDocument,
    "\n  query AllNursingNeedItems {\n    nursingNeedItems {\n      id\n      itemCode\n      points\n      maxDays\n      medicalProcedureMasterId\n      medicineMasterId\n      effectiveFrom\n    }\n  }\n": typeof types.AllNursingNeedItemsDocument,
    "\n  mutation RegisterNursingNeedItem($input: NursingNeedItemInput!) {\n    registerNursingNeedItem(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterNursingNeedItemDocument,
    "\n  query ScoreTableRevisions {\n    scoreTableRevisions {\n      id\n      name\n      effectiveFrom\n      status\n      confirmedAt\n    }\n  }\n": typeof types.ScoreTableRevisionsDocument,
    "\n  query RegularPrescriptionPlans {\n    regularPrescriptionPlans {\n      schedule {\n        id\n        name\n        cycleDays\n        prescriptionWeekday\n        deadlineDaysBefore\n        deadlineTime\n        appliedFrom\n      }\n      wardIds\n      dates {\n        id\n        prescriptionDate\n        deadlineAt\n        isModified\n      }\n    }\n  }\n": typeof types.RegularPrescriptionPlansDocument,
    "\n  mutation RegisterRegularPrescriptionSchedule($input: RegularPrescriptionScheduleInput!) {\n    registerRegularPrescriptionSchedule(input: $input) {\n      schedule {\n        id\n      }\n    }\n  }\n": typeof types.RegisterRegularPrescriptionScheduleDocument,
    "\n  mutation AddRegularPrescriptionDate($scheduleId: Long!, $date: Date!, $deadlineAt: DateTime) {\n    addRegularPrescriptionDate(scheduleId: $scheduleId, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n": typeof types.AddRegularPrescriptionDateDocument,
    "\n  mutation ChangeRegularPrescriptionDate($id: Long!, $date: Date!, $deadlineAt: DateTime) {\n    changeRegularPrescriptionDate(id: $id, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n": typeof types.ChangeRegularPrescriptionDateDocument,
    "\n  mutation RemoveRegularPrescriptionDate($id: Long!) {\n    removeRegularPrescriptionDate(id: $id)\n  }\n": typeof types.RemoveRegularPrescriptionDateDocument,
    "\n  query AllOrderSets($on: Date!) {\n    orderSets(on: $on, includesAll: true) {\n      orderSet {\n        id\n        name\n        kind\n        accountingScope\n        orderSetFolderId\n        validFrom\n        validTo\n      }\n      items {\n        itemKind\n        displayName\n        content\n      }\n    }\n    facilityMedicines(on: $on, includesAll: true) {\n      facilityMedicine {\n        id\n      }\n      medicine {\n        code\n      }\n    }\n    orderSetsWithAbolishedCodes(on: $on) {\n      orderSet {\n        id\n      }\n      codes\n    }\n    orderSetFolders {\n      id\n      name\n    }\n  }\n": typeof types.AllOrderSetsDocument,
    "\n  query OrderSetContent($id: Long!, $on: Date!) {\n    expandOrderSet(orderSetId: $id, startDate: $on) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n": typeof types.OrderSetContentDocument,
    "\n  mutation RegisterOrderSet($input: OrderSetInput!) {\n    registerOrderSet(input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": typeof types.RegisterOrderSetDocument,
    "\n  mutation ChangeOrderSet($id: Long!, $effectiveFrom: Date!, $input: OrderSetInput!) {\n    changeOrderSet(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": typeof types.ChangeOrderSetDocument,
    "\n  mutation UpdateOrderSet($id: Long!, $input: OrderSetInput!) {\n    updateOrderSet(id: $id, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": typeof types.UpdateOrderSetDocument,
    "\n  mutation EndOrderSet($id: Long!, $lastDay: Date!) {\n    endOrderSet(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": typeof types.EndOrderSetDocument,
    "\n  mutation RegisterOrderSetFolder($name: String!) {\n    registerOrderSetFolder(name: $name) {\n      id\n    }\n  }\n": typeof types.RegisterOrderSetFolderDocument,
    "\n  query AllRecordTemplates {\n    recordTemplates {\n      id\n      name\n      clinicalDocumentTypeId\n      content\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n": typeof types.AllRecordTemplatesDocument,
    "\n  mutation RegisterRecordTemplate($input: RecordTemplateInput!) {\n    registerRecordTemplate(input: $input) {\n      id\n    }\n  }\n": typeof types.RegisterRecordTemplateDocument,
    "\n  mutation UpdateRecordTemplate($id: Long!, $input: RecordTemplateInput!) {\n    updateRecordTemplate(id: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateRecordTemplateDocument,
    "\n  mutation RemoveRecordTemplate($id: Long!) {\n    removeRecordTemplate(id: $id)\n  }\n": typeof types.RemoveRecordTemplateDocument,
    "\n  query StaffSettings {\n    staffMembers {\n      permissions\n      staff {\n        id\n        name\n        kana\n        email\n        role\n        occupation\n        departmentId\n        narcoticLicenseNumber\n        joinedOn\n        retiredOn\n      }\n    }\n    doctorOccupations: occupations(role: \"医師\")\n    otherOccupations: occupations(role: \"職員\")\n  }\n": typeof types.StaffSettingsDocument,
    "\n  mutation InviteStaff($input: StaffInput!) {\n    inviteStaff(input: $input) {\n      id\n    }\n  }\n": typeof types.InviteStaffDocument,
    "\n  mutation UpdateStaff($id: Long!, $input: StaffChangeInput!) {\n    updateStaff(staffId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.UpdateStaffDocument,
    "\n  mutation DeleteStaffAccount($id: Long!) {\n    deleteStaffAccount(staffId: $id) {\n      id\n    }\n  }\n": typeof types.DeleteStaffAccountDocument,
    "\n  mutation GrantPermission($id: Long!, $permission: StaffPermissionPermission!) {\n    grantPermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n": typeof types.GrantPermissionDocument,
    "\n  mutation RevokePermission($id: Long!, $permission: StaffPermissionPermission!) {\n    revokePermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n": typeof types.RevokePermissionDocument,
    "\n  mutation SetSimulatedQualificationSystem($isAvailable: Boolean!) {\n    setSimulatedQualificationSystem(isAvailable: $isAvailable)\n  }\n": typeof types.SetSimulatedQualificationSystemDocument,
    "\n  mutation SetSimulatedPaymentMachine($isAvailable: Boolean!) {\n    setSimulatedPaymentMachine(isAvailable: $isAvailable)\n  }\n": typeof types.SetSimulatedPaymentMachineDocument,
    "\n  query SimulatorStatus {\n    simulatorStatus {\n      claimRejection\n      isPaymentMachineAvailable\n      isPrescriptionServiceAvailable\n      isQualificationSystemAvailable\n    }\n  }\n": typeof types.SimulatorStatusDocument,
    "\n  mutation SetSimulatedPrescriptionService($isAvailable: Boolean!) {\n    setSimulatedPrescriptionService(isAvailable: $isAvailable)\n  }\n": typeof types.SetSimulatedPrescriptionServiceDocument,
    "\n  mutation SetSimulatedClaimRejection($reason: String) {\n    setSimulatedClaimRejection(reason: $reason) {\n      claimRejection\n    }\n  }\n": typeof types.SetSimulatedClaimRejectionDocument,
    "\n  query AcceptedClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n        fileName\n        status\n        receiptCount\n      }\n    }\n  }\n": typeof types.AcceptedClaimFilesDocument,
    "\n  mutation ReturnSimulatedReceipts($claimFileId: Long!, $claims: [SimulatedReturnInput!]!) {\n    returnSimulatedReceipts(claimFileId: $claimFileId, claims: $claims) {\n      fileName\n    }\n  }\n": typeof types.ReturnSimulatedReceiptsDocument,
    "\n  mutation IssueSimulatedNotice(\n    $claimFileId: Long!\n    $kind: ReviewNoticeKind!\n    $changes: [SimulatedReviewInput!]!\n    $paidAmount: Decimal\n  ) {\n    issueSimulatedNotice(claimFileId: $claimFileId, kind: $kind, changes: $changes, paidAmount: $paidAmount) {\n      fileName\n    }\n  }\n": typeof types.IssueSimulatedNoticeDocument,
    "\n  mutation PlanHospitalization($patientId: Long!, $input: HospitalizationInput!) {\n    planHospitalization(patientId: $patientId, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": typeof types.PlanHospitalizationDocument,
    "\n  mutation UpdateHospitalization($id: Long!, $input: HospitalizationInput!) {\n    updateHospitalization(id: $id, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": typeof types.UpdateHospitalizationDocument,
    "\n  query OtherStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n    }\n  }\n": typeof types.OtherStaysDocument,
    "\n  query BedChoices($on: Date!) {\n    availableWards(on: $on) {\n      ward {\n        id\n        name\n      }\n      rooms {\n        id\n        name\n        bedCount\n        roomCharge\n      }\n    }\n    wardStatus(date: $on) {\n      wards {\n        rooms {\n          room {\n            id\n            bedCount\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n          }\n        }\n      }\n    }\n  }\n": typeof types.BedChoicesDocument,
    "\n  mutation AssessNursingNeed($id: Long!, $date: Date!, $input: NursingNeedBInput!) {\n    assessNursingNeed(hospitalizationId: $id, date: $date, input: $input) {\n      state\n    }\n  }\n": typeof types.AssessNursingNeedDocument,
    "\n  mutation ExcludeFromNursingNeed($id: Long!, $date: Date!, $reason: NursingNeedAssessmentExcludedReason!) {\n    excludeFromNursingNeed(hospitalizationId: $id, date: $date, reason: $reason) {\n      state\n    }\n  }\n": typeof types.ExcludeFromNursingNeedDocument,
    "\n  query NursingNeeds($wardId: Long!, $date: Date!, $monthStart: Date!) {\n    nursingNeeds(wardId: $wardId, date: $date) {\n      hospitalizationId\n      dayNumber\n      isAssessmentDay\n      isAlwaysExcluded\n      state\n      excludedReason\n      aPoints\n      bPoints\n      cPoints\n      items\n      bDetail\n      bAssessedOn\n      meetsStandard\n      patient {\n        patientNumber\n        name\n      }\n    }\n    nursingNeedSummary(wardId: $wardId, from: $monthStart, to: $date) {\n      nursingNeedType\n      matchingDays\n      assessedDays\n      ratio\n      ambulanceCoefficient\n      index\n      unassessedDays\n    }\n  }\n": typeof types.NursingNeedsDocument,
    "\n  mutation PrintPatientLabel($kind: BarcodeLabelKind!, $patientId: Long!) {\n    printLabels(kind: $kind, patientId: $patientId) {\n      kind\n      label {\n        code\n      }\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n      stay {\n        ward {\n          name\n        }\n        room {\n          name\n          bedCount\n        }\n        location {\n          bedPosition\n        }\n        department {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": typeof types.PrintPatientLabelDocument,
    "\n  mutation SaveWardPlan($wardId: Long!, $version: Int!, $input: WardPlanInput!) {\n    saveWardPlan(wardId: $wardId, version: $version, input: $input) {\n      version\n    }\n  }\n": typeof types.SaveWardPlanDocument,
    "\n  mutation DeleteWardPlan($wardId: Long!, $version: Int!) {\n    deleteWardPlan(wardId: $wardId, version: $version)\n  }\n": typeof types.DeleteWardPlanDocument,
    "\n  query WardPlan($wardId: Long!, $on: Date!) {\n    wardPlan(wardId: $wardId, on: $on) {\n      columns\n      rows\n      version\n      items {\n        kind\n        roomId\n        label\n        x\n        y\n        width\n        height\n      }\n    }\n  }\n": typeof types.WardPlanDocument,
    "\n  query RoomConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      state\n      consent {\n        roomId\n      }\n    }\n  }\n": typeof types.RoomConsentsDocument,
    "\n  mutation UpdateRoomMemo($roomId: Long!, $memo: String) {\n    updateRoomMemo(roomId: $roomId, memo: $memo) {\n      id\n    }\n  }\n": typeof types.UpdateRoomMemoDocument,
    "\n  mutation PlanTransfer($id: Long!, $input: TransferInput!) {\n    planTransfer(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.PlanTransferDocument,
    "\n  mutation PlanDepartmentChange($id: Long!, $input: DepartmentChangeInput!) {\n    planDepartmentChange(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n": typeof types.PlanDepartmentChangeDocument,
    "\n  mutation PlanDischarge($id: Long!, $plannedOn: Date!, $plannedAt: DateTime) {\n    planDischarge(hospitalizationId: $id, plannedOn: $plannedOn, plannedAt: $plannedAt) {\n      dayNumber\n    }\n  }\n": typeof types.PlanDischargeDocument,
    "\n  mutation CompleteAdmission($id: Long!, $admittedAt: DateTime) {\n    completeAdmission(id: $id, admittedAt: $admittedAt) {\n      dayNumber\n    }\n  }\n": typeof types.CompleteAdmissionDocument,
    "\n  mutation CompleteDischarge($id: Long!, $dischargedAt: DateTime, $destination: String!) {\n    completeDischarge(hospitalizationId: $id, dischargedAt: $dischargedAt, dischargeDestination: $destination) {\n      dayNumber\n    }\n  }\n": typeof types.CompleteDischargeDocument,
    "\n  mutation RegisterOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    registerOutsideVisit(hospitalizationId: $id, input: $input) {\n      explanation\n    }\n  }\n": typeof types.RegisterOutsideVisitDocument,
    "\n  mutation UpdateOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    updateOutsideVisit(id: $id, input: $input) {\n      explanation\n    }\n  }\n": typeof types.UpdateOutsideVisitDocument,
    "\n  mutation RemoveOutsideVisit($id: Long!) {\n    removeOutsideVisit(id: $id)\n  }\n": typeof types.RemoveOutsideVisitDocument,
    "\n  query PrepareOutsideVisit($id: Long!, $visitedOn: Date!, $claim: OutsideClaimInput!) {\n    prepareOutsideVisit(hospitalizationId: $id, visitedOn: $visitedOn, claim: $claim) {\n      deductionPercent\n      settlement\n      ward {\n        isDpc\n      }\n      referralLetters {\n        id\n        title\n        storageKey\n      }\n    }\n  }\n": typeof types.PrepareOutsideVisitDocument,
    "\n  mutation CancelHospitalization($id: Long!) {\n    cancelHospitalization(id: $id)\n  }\n": typeof types.CancelHospitalizationDocument,
    "\n  mutation CancelDischarge($id: Long!) {\n    cancelDischarge(hospitalizationId: $id) {\n      dayNumber\n    }\n  }\n": typeof types.CancelDischargeDocument,
    "\n  mutation CompleteTransfer($id: Long!, $actual: TransferInput) {\n    completeTransfer(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n": typeof types.CompleteTransferDocument,
    "\n  mutation CancelTransfer($id: Long!) {\n    cancelTransfer(id: $id)\n  }\n": typeof types.CancelTransferDocument,
    "\n  mutation CompleteDepartmentChange($id: Long!, $actual: DepartmentChangeInput) {\n    completeDepartmentChange(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n": typeof types.CompleteDepartmentChangeDocument,
    "\n  mutation CancelDepartmentChange($id: Long!) {\n    cancelDepartmentChange(id: $id)\n  }\n": typeof types.CancelDepartmentChangeDocument,
    "\n  query Stay($id: Long!) {\n    hospitalization(id: $id) {\n      dayNumber\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        dischargedAt\n        feeStartDate\n        dischargeDestination\n        admissionSource\n        admissionSourceName\n        isEmergency\n        isCommunityCareTarget\n        isOver90DaysExempt\n        over90DaysReason\n      }\n      patient {\n        id\n        patientNumber\n        name\n        birthDate\n        sex\n      }\n      location {\n        bedPosition\n      }\n      ward {\n        id\n        name\n      }\n      room {\n        id\n        name\n        bedCount\n      }\n      department {\n        id\n        name\n      }\n      doctor {\n        id\n        name\n      }\n    }\n    movementHistory(hospitalizationId: $id) {\n      locations {\n        id\n        isCompleted\n        movedAt\n        wardId\n        roomId\n        bedPosition\n      }\n      departments {\n        id\n        isCompleted\n        startDate\n        departmentId\n        doctorId\n      }\n    }\n    outsideVisits(hospitalizationId: $id) {\n      explanation\n      outsideVisit {\n        id\n        visitedOn\n        institutionName\n        institutionCode\n        departmentName\n        reason\n        deductionPercent\n        settlement\n        claim {\n          includesBundledServices\n          includesExpensiveScan\n          isSettledByAgreement\n        }\n      }\n    }\n  }\n": typeof types.StayDocument,
    "\n  query WardTasks($wardId: Long!, $date: Date!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      isOverdue\n      performerName\n      roomName\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n      record {\n        ...AdministrationFields\n      }\n    }\n  }\n": typeof types.WardTasksDocument,
    "\n  query PatientByWristband($code: String!) {\n    patientByWristband(code: $code) {\n      patient {\n        id\n        name\n      }\n    }\n  }\n": typeof types.PatientByWristbandDocument,
    "\n  query DischargedPatients($wardId: Long) {\n    patientList(category: \"退院済み\", wardId: $wardId, limit: 100) {\n      hospitalization {\n        hospitalization {\n          id\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n      }\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n        }\n      }\n    }\n  }\n": typeof types.DischargedPatientsDocument,
    "\n  query WardOverview($date: Date!) {\n    wardOverview(date: $date) {\n      bedCount\n      occupiedBeds\n      occupancyRate\n      wards {\n        bedCount\n        occupiedBeds\n        ward {\n          id\n          name\n          wardType\n        }\n      }\n    }\n  }\n": typeof types.WardOverviewDocument,
    "\n  fragment WardMovementFields on WardMovement {\n    kind\n    hospitalizationId\n    plannedOn\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n    }\n    fromWard {\n      name\n    }\n    fromRoom {\n      name\n    }\n    toWard {\n      name\n    }\n    toRoom {\n      id\n      name\n    }\n  }\n": typeof types.WardMovementFieldsFragmentDoc,
    "\n  query WardStatus($date: Date!, $wardId: Long) {\n    wardStatus(date: $date, wardId: $wardId) {\n      unassigned {\n        ...WardMovementFields\n      }\n      arrivals {\n        ...WardMovementFields\n      }\n      departures {\n        ...WardMovementFields\n      }\n      wards {\n        occupancy {\n          ward {\n            id\n            name\n          }\n        }\n        rooms {\n          occupiedBeds\n          sex\n          room {\n            id\n            name\n            wardId\n            bedCount\n            roomCharge\n            memo\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n            dayNumber\n            plannedDischargeOn\n            daysUntilDischarge\n            patient {\n              id\n              patientNumber\n              name\n              kana\n              birthDate\n              sex\n            }\n            alerts {\n              ...PatientAlerts\n            }\n            department {\n              name\n            }\n            doctor {\n              id\n              name\n            }\n          }\n        }\n      }\n    }\n  }\n": typeof types.WardStatusDocument,
    "\n  query WardWork($wardId: Long!, $date: Date!, $needsAssessment: Boolean!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      rp {\n        usageName\n      }\n    }\n    nursingNeeds(wardId: $wardId, date: $date) @include(if: $needsAssessment) {\n      state\n    }\n  }\n": typeof types.WardWorkDocument,
    "\n  query VitalsCategory {\n    measurementCategories {\n      category {\n        id\n        name\n        isStandard\n      }\n    }\n  }\n": typeof types.VitalsCategoryDocument,
    "\n  query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {\n    wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      items {\n        isVisible\n        item {\n          id\n          name\n          unit\n          inputType\n          decimalPlaces\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n": typeof types.WardMeasurementSheetsDocument,
    "\n  mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {\n    saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {\n      recordedBy\n    }\n  }\n": typeof types.SaveWardMeasurementsDocument,
    "\n  query Doctors {\n    staffMembers {\n      staff {\n        id\n        name\n        role\n        joinedOn\n        retiredOn\n      }\n    }\n  }\n": typeof types.DoctorsDocument,
    "\n  query Wards {\n    hospitalSettings {\n      wards {\n        ward {\n          id\n          name\n          validTo\n          isDpc\n        }\n        rooms {\n          id\n          name\n          bedCount\n          validTo\n        }\n      }\n    }\n  }\n": typeof types.WardsDocument,
    "\n  query VisitPurposes($on: Date) {\n    visitPurposes(on: $on) {\n      id\n      name\n    }\n  }\n": typeof types.VisitPurposesDocument,
    "\n  query Departments($on: Date) {\n    departments(on: $on) {\n      id\n      name\n    }\n  }\n": typeof types.DepartmentsDocument,
    "\n  query Me {\n    home {\n      permissions\n      medicalInstitution {\n        name\n        hintStartedOn\n      }\n      staff {\n        id\n        name\n        role\n        occupation\n        hpkiVerifiedAt\n      }\n    }\n  }\n": typeof types.MeDocument,
    "\n  query StaffNames {\n    staffMembers {\n      staff {\n        id\n        name\n      }\n    }\n  }\n": typeof types.StaffNamesDocument,
};
const documents: Documents = {
    "\n  mutation StartGuideAi {\n    startGuideAi\n  }\n": types.StartGuideAiDocument,
    "\n  mutation VerifyDemoPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n": types.VerifyDemoPerformerDocument,
    "\n  mutation Logout($refreshToken: String!) {\n    logout(refreshToken: $refreshToken)\n  }\n": types.LogoutDocument,
    "\n  mutation RefreshLogin($refreshToken: String!) {\n    refreshLogin(refreshToken: $refreshToken) {\n      accessToken\n    }\n  }\n": types.RefreshLoginDocument,
    "\n  query Home {\n    home {\n      staff {\n        id\n        name\n        role\n        occupation\n      }\n      medicalInstitution {\n        name\n      }\n    }\n  }\n": types.HomeDocument,
    "\n  mutation Login($email: String!, $password: String!, $otp: String!) {\n    login(email: $email, password: $password, otp: $otp) {\n      accessToken\n      refreshToken\n      medicalInstitutions {\n        id\n        name\n      }\n    }\n  }\n": types.LoginDocument,
    "\n  query PatientBand($patientId: Long!, $today: Date!) {\n    patient(id: $patientId) {\n      age\n      hasSameName\n      alerts {\n        ...PatientAlerts\n      }\n      patient {\n        ...PatientBasics\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n      }\n    }\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n      }\n    }\n  }\n": types.PatientBandDocument,
    "\n  mutation RegisterTrafficAccident(\n    $patientId: Long!\n    $input: TrafficAccidentInput!\n    $accidentInsuranceId: Long\n    $acceptsSameDate: Boolean\n  ) {\n    registerTrafficAccident(\n      patientId: $patientId\n      input: $input\n      accidentInsuranceId: $accidentInsuranceId\n      acceptsSameDate: $acceptsSameDate\n    ) {\n      accident {\n        id\n      }\n    }\n  }\n": types.RegisterTrafficAccidentDocument,
    "\n  mutation ChangeTrafficAccident($id: Long!, $input: TrafficAccidentInput!) {\n    changeTrafficAccident(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.ChangeTrafficAccidentDocument,
    "\n  query AutoInsurers {\n    autoInsurers {\n      id\n      name\n    }\n  }\n": types.AutoInsurersDocument,
    "\n  mutation RegisterAutoInsurer($input: AutoInsurerInput!) {\n    registerAutoInsurer(input: $input) {\n      id\n    }\n  }\n": types.RegisterAutoInsurerDocument,
    "\n  mutation AddAccidentInsurer($accidentId: Long!, $input: AccidentInsurerInput!) {\n    addAccidentInsurer(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.AddAccidentInsurerDocument,
    "\n  mutation ChangeAccidentInsurer($id: Long!, $input: AccidentInsurerInput!) {\n    changeAccidentInsurer(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.ChangeAccidentInsurerDocument,
    "\n  mutation RegisterDisclosureConsent($accidentId: Long!, $input: DisclosureConsentInput!) {\n    registerDisclosureConsent(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.RegisterDisclosureConsentDocument,
    "\n  mutation RecordInsurerContact($accidentId: Long!, $input: InsurerContactInput!) {\n    recordInsurerContact(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.RecordInsurerContactDocument,
    "\n  query TrafficAccidentList {\n    trafficAccidentList(limit: 500) {\n      hasMore\n      accidents {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n        }\n        accident {\n          id\n          accidentDate\n          status\n        }\n        route {\n          insurerName\n          route {\n            method\n          }\n        }\n        tasks {\n          kind\n          message\n          days\n        }\n      }\n    }\n  }\n": types.TrafficAccidentListDocument,
    "\n  fragment CertificateFields on AccidentCertificateView {\n    doctorName\n    certificate {\n      id\n      version\n      status\n      doctorId\n      periodStart\n      periodEnd\n      treatmentStartedOn\n      inpatientFrom\n      inpatientTo\n      inpatientDays\n      outpatientFrom\n      outpatientTo\n      outpatientActualDays\n      course\n      findings\n      initialConsciousness\n      preExisting\n      fixationKind\n      fixationFrom\n      fixationTo\n      attendantReason\n      attendantFrom\n      attendantTo\n      residualDisability\n      outcome\n      healedOn\n      confirmedAt\n    }\n    diseases {\n      patientDiseaseId\n      displayName\n      startedOn\n    }\n  }\n": types.CertificateFieldsFragmentDoc,
    "\n  fragment FindingFields on ResidualDisabilityFinding {\n    kind\n    site\n    movement\n    passiveRight\n    passiveLeft\n    activeRight\n    activeLeft\n    description\n  }\n": types.FindingFieldsFragmentDoc,
    "\n  fragment ResidualCertificateFields on ResidualCertificateView {\n    doctorName\n    needsRevision\n    certificate {\n      id\n      version\n      status\n      symptomFixedOn\n      occupation\n      diseaseNames\n      inpatientDays\n      outpatientActualDays\n      preExisting\n      subjectiveSymptoms\n      objectiveFindings\n      prospect\n      confirmedAt\n      handedOn\n      handedTo\n    }\n    findings {\n      ...FindingFields\n    }\n  }\n": types.ResidualCertificateFieldsFragmentDoc,
    "\n  fragment TrafficAccidentFields on TrafficAccidentView {\n    calculatedTotal\n    notices\n    accident {\n      id\n      patientId\n      status\n      accidentDate\n      accidentTime\n      firstVisitOn\n      workRelation\n      situation\n      counterpart\n      policeReport\n      place\n      injuredSite\n      previousInstitution\n      previousFirstVisitOn\n      memo\n      endedOn\n      endedBy\n      endChangedReason\n    }\n    routes {\n      insuranceName\n      insurerName\n      explainedByName\n      route {\n        id\n        method\n        startDate\n        endDate\n        endReason\n        endNote\n        correctionNote\n        coveredRange\n        explainedOn\n        illnessReportStatus\n        illnessReportOn\n        copaymentPayer\n        trafficAccidentInsurerId\n      }\n    }\n    insurers {\n      accidentInsurer {\n        id\n        autoInsurerId\n        role\n        claimNumber\n        policyNumber\n        contactPerson\n        contactPhone\n      }\n      autoInsurer {\n        name\n      }\n    }\n    consents {\n      insurerName\n      documents\n      consent {\n        id\n        trafficAccidentInsurerId\n        consentedOn\n        signer\n        revokedOn\n      }\n    }\n    contacts {\n      insurerName\n      staffName\n      contact {\n        id\n        contactedAt\n        direction\n        kind\n        content\n      }\n    }\n    certificates {\n      ...CertificateFields\n    }\n    residualCertificates {\n      ...ResidualCertificateFields\n    }\n    deadlines {\n      kind\n      lastDay\n      daysLeft\n    }\n  }\n": types.TrafficAccidentFieldsFragmentDoc,
    "\n  query PatientTrafficAccidents($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      ...TrafficAccidentFields\n    }\n  }\n": types.PatientTrafficAccidentsDocument,
    "\n  fragment AmountFields on StatementAmounts {\n    technical\n    medicine\n    examination\n    other\n    total\n  }\n": types.AmountFieldsFragmentDoc,
    "\n  fragment AccidentMonthFields on AccidentMonth {\n    treatmentMonth\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    isOngoing\n    billedAmount\n    insurerName\n    revisedAmount\n    difference\n    amounts {\n      ...AmountFields\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    route {\n      id\n      method\n      startDate\n      endDate\n      patientTrafficAccidentId\n      copaymentPayer\n      trafficAccidentInsurerId\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      insurerPaidAmount\n      balance\n    }\n    statement {\n      ...StatementFields\n    }\n    collection {\n      paidAmount\n      remainingAmount\n      overpaidAmount\n      needsHandling\n      lateDays\n      delay\n      payments {\n        amount\n        isCanceled\n        payment {\n          id\n          paidOn\n        }\n      }\n    }\n  }\n": types.AccidentMonthFieldsFragmentDoc,
    "\n  fragment StatementFields on AccidentStatement {\n    id\n    version\n    status\n    purpose\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    technicalPoints\n    medicinePoints\n    technicalUnitPrice\n    medicineUnitPrice\n    technicalRatePercent\n    examinationAmount\n    billedAmount\n    sentOn\n    dueOn\n    needsRevision\n    accidentPaymentRouteId\n    accidentCertificateId\n    trafficAccidentInsurerId\n    shortfallHandling\n    shortfallReason\n  }\n": types.StatementFieldsFragmentDoc,
    "\n  query AccidentMonths($accidentId: Long!) {\n    accidentMonths(accidentId: $accidentId) {\n      ...AccidentMonthFields\n    }\n  }\n": types.AccidentMonthsDocument,
    "\n  query PatientAccidentDates($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n        accidentDate\n      }\n    }\n  }\n": types.PatientAccidentDatesDocument,
    "\n  query PrepareAccidentCertificate($accidentId: Long!, $from: Date!, $to: Date!) {\n    prepareAccidentCertificate(accidentId: $accidentId, from: $from, to: $to) {\n      certificate {\n        id\n        status\n        doctorId\n        periodStart\n        periodEnd\n        treatmentStartedOn\n        inpatientDays\n        outpatientActualDays\n        course\n        findings\n        initialConsciousness\n        preExisting\n        fixationKind\n        fixationFrom\n        fixationTo\n        attendantReason\n        attendantFrom\n        attendantTo\n        residualDisability\n        outcome\n        healedOn\n      }\n      diseases {\n        patientDiseaseId\n      }\n      previous {\n        certificate {\n          periodStart\n          course\n        }\n      }\n      recorded {\n        inpatientDays\n        outpatientActualDays\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n": types.PrepareAccidentCertificateDocument,
    "\n  mutation SaveAccidentCertificate($accidentId: Long!, $id: Long, $input: AccidentCertificateInput!) {\n    saveAccidentCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n": types.SaveAccidentCertificateDocument,
    "\n  mutation ConfirmAccidentCertificate($id: Long!) {\n    confirmAccidentCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n": types.ConfirmAccidentCertificateDocument,
    "\n  query AccidentCertificateDocument($id: Long!) {\n    accidentCertificate(id: $id) {\n      ...CertificateDocumentFields\n    }\n  }\n": types.AccidentCertificateDocumentDocument,
    "\n  fragment CertificateDocumentFields on AccidentCertificateDocument {\n    patientName\n    patientBirthDate\n    patientAddress\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    certificate {\n      ...CertificateFields\n    }\n  }\n": types.CertificateDocumentFieldsFragmentDoc,
    "\n  mutation EndAccidentTreatment(\n    $accidentId: Long!\n    $status: PatientTrafficAccidentStatus!\n    $on: Date!\n    $changedReason: String\n  ) {\n    endAccidentTreatment(accidentId: $accidentId, status: $status, on: $on, changedReason: $changedReason) {\n      notices\n    }\n  }\n": types.EndAccidentTreatmentDocument,
    "\n  mutation ResumeAccidentTreatment($accidentId: Long!, $reason: String!) {\n    resumeAccidentTreatment(accidentId: $accidentId, reason: $reason) {\n      notices\n    }\n  }\n": types.ResumeAccidentTreatmentDocument,
    "\n  query PrepareResidualCertificate($accidentId: Long!) {\n    prepareResidualCertificate(accidentId: $accidentId) {\n      certificate {\n        id\n        status\n        occupation\n        diseaseNames\n        inpatientDays\n        outpatientActualDays\n        preExisting\n        subjectiveSymptoms\n        objectiveFindings\n        prospect\n        symptomFixedOn\n      }\n      findings {\n        ...FindingFields\n      }\n      accidentDate\n      recorded {\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n": types.PrepareResidualCertificateDocument,
    "\n  mutation SaveResidualCertificate($accidentId: Long!, $id: Long, $input: ResidualCertificateInput!) {\n    saveResidualCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n": types.SaveResidualCertificateDocument,
    "\n  mutation ConfirmResidualCertificate($id: Long!) {\n    confirmResidualCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n": types.ConfirmResidualCertificateDocument,
    "\n  mutation RecordResidualHandover(\n    $id: Long!\n    $to: ResidualDisabilityCertificateHandedTo!\n    $on: Date!\n    $accidentInsurerId: Long\n  ) {\n    recordResidualCertificateHandover(id: $id, to: $to, on: $on, accidentInsurerId: $accidentInsurerId) {\n      certificate {\n        id\n      }\n    }\n  }\n": types.RecordResidualHandoverDocument,
    "\n  query ResidualCertificateDocument($id: Long!) {\n    residualCertificate(id: $id) {\n      accidentDate\n      patientName\n      patientBirthDate\n      patientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      certificate {\n        ...ResidualCertificateFields\n      }\n    }\n  }\n": types.ResidualCertificateDocumentDocument,
    "\n  query InsurerClaims {\n    insurerClaims {\n      isLate\n      claimNumber\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      accident {\n        id\n      }\n      insurer {\n        id\n        name\n      }\n      month {\n        ...AccidentMonthFields\n      }\n    }\n  }\n": types.InsurerClaimsDocument,
    "\n  mutation ConfirmAccidentStatements($inputs: [AccidentStatementInput!]!) {\n    confirmAccidentStatements(inputs: $inputs) {\n      paymentRouteId\n      scope\n      periodStart\n      reasons\n    }\n  }\n": types.ConfirmAccidentStatementsDocument,
    "\n  mutation CancelInsurerPayment($id: Long!) {\n    cancelInsurerPayment(id: $id) {\n      payment {\n        id\n      }\n    }\n  }\n": types.CancelInsurerPaymentDocument,
    "\n  mutation RecordIllnessReport($routeId: Long!, $on: Date!) {\n    recordIllnessReport(routeId: $routeId, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n": types.RecordIllnessReportDocument,
    "\n  mutation RevokeDisclosureConsent($id: Long!, $on: Date!) {\n    revokeDisclosureConsent(id: $id, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n": types.RevokeDisclosureConsentDocument,
    "\n  mutation RegisterInsurerPayment($input: InsurerPaymentInput!) {\n    registerInsurerPayment(input: $input) {\n      payment {\n        id\n      }\n    }\n  }\n": types.RegisterInsurerPaymentDocument,
    "\n  mutation SettleStatementDifference($id: Long!, $handling: AccidentStatementShortfallHandling!, $reason: String!) {\n    settleStatementDifference(id: $id, handling: $handling, reason: $reason) {\n      id\n    }\n  }\n": types.SettleStatementDifferenceDocument,
    "\n  mutation DecidePaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    decidePaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n": types.DecidePaymentRouteDocument,
    "\n  mutation SwitchPaymentRoute(\n    $accidentId: Long!\n    $startDate: Date!\n    $input: PaymentRouteInput!\n    $reason: AccidentPaymentRouteEndReason!\n    $note: String\n  ) {\n    switchPaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input, reason: $reason, note: $note) {\n      accident {\n        id\n      }\n    }\n  }\n": types.SwitchPaymentRouteDocument,
    "\n  query PreviewRouteSwitch($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    previewRouteSwitch(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      blockers\n      accountings {\n        date\n        paidAmount\n        isSettledInBatch\n      }\n      calendars {\n        calendar {\n          yearMonth\n          isLocked\n        }\n        dates\n        paidAmount\n      }\n      statements {\n        hasRest\n        statement {\n          id\n          periodStart\n          periodEnd\n        }\n      }\n    }\n  }\n": types.PreviewRouteSwitchDocument,
    "\n  query PreviewAccidentStatement($input: AccidentStatementInput!) {\n    previewAccidentStatement(input: $input) {\n      ...AccidentStatementViewFields\n    }\n  }\n": types.PreviewAccidentStatementDocument,
    "\n  query AccidentStatement($id: Long!) {\n    accidentStatement(id: $id) {\n      ...AccidentStatementViewFields\n    }\n  }\n": types.AccidentStatementDocument,
    "\n  mutation ConfirmAccidentStatement($input: AccidentStatementInput!) {\n    confirmAccidentStatement(input: $input) {\n      statement {\n        id\n      }\n    }\n  }\n": types.ConfirmAccidentStatementDocument,
    "\n  mutation CancelAccidentStatement($id: Long!) {\n    cancelAccidentStatement(id: $id) {\n      id\n    }\n  }\n": types.CancelAccidentStatementDocument,
    "\n  mutation RecordStatementSent($id: Long!, $on: Date!) {\n    recordStatementSent(id: $id, on: $on) {\n      id\n    }\n  }\n": types.RecordStatementSentDocument,
    "\n  mutation ChangeStatementDueDate($id: Long!, $on: Date!) {\n    changeStatementDueDate(id: $id, on: $on) {\n      id\n    }\n  }\n": types.ChangeStatementDueDateDocument,
    "\n  query StatementCertificate($id: Long!, $accidentInsurerId: Long) {\n    accidentCertificate(id: $id, accidentInsurerId: $accidentInsurerId) {\n      ...CertificateDocumentFields\n    }\n  }\n": types.StatementCertificateDocument,
    "\n  fragment AccidentStatementViewFields on AccidentStatementView {\n    amounts {\n      ...AmountFields\n    }\n    statement {\n      ...StatementFields\n      autoLiabilityStandardId\n    }\n    header {\n      recipientName\n      recipientDepartment\n      contactPerson\n      claimNumber\n      policyNumber\n      patientName\n      patientNumber\n      patientBirthDate\n      accidentDate\n      diseaseNames\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n    }\n    lines {\n      categoryCode\n      name\n      remark\n      statementColumn\n      points\n      amount\n      times\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      balance\n    }\n    feeInvoice {\n      ...InvoiceFields\n    }\n  }\n": types.AccidentStatementViewFieldsFragmentDoc,
    "\n  query InsurerMailings($ids: [Long!]!) {\n    insurerMailings(statementIds: $ids) {\n      recipientName\n      recipientDepartment\n      recipientPostalCode\n      recipientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      totalAmount\n      statements {\n        ...AccidentStatementViewFields\n      }\n      certificates {\n        ...CertificateDocumentFields\n      }\n    }\n  }\n": types.InsurerMailingsDocument,
    "\n  mutation AdministerManually($taskId: Long!, $input: ManualAdministrationInput!) {\n    administerManually(taskId: $taskId, input: $input) {\n      status\n    }\n  }\n": types.AdministerManuallyDocument,
    "\n  mutation SkipTask($taskId: Long!, $reason: String!) {\n    skipTask(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n": types.SkipTaskDocument,
    "\n  mutation CancelAdministration($taskId: Long!, $reason: String!) {\n    cancelAdministration(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n": types.CancelAdministrationDocument,
    "\n  query AdministrationHistory($orderId: Long!) {\n    administrationHistory(orderId: $orderId) {\n      event\n      occurredAt\n      staffName\n      note\n      verifiedByBarcode\n      rpNumber\n      task {\n        ...TaskFields\n      }\n    }\n  }\n": types.AdministrationHistoryDocument,
    "\n  fragment TaskFields on Task {\n    id\n    orderId\n    scheduledDate\n    scheduledTime\n    timing\n  }\n": types.TaskFieldsFragmentDoc,
    "\n  fragment AdministrationFields on AdministrationRecord {\n    performedAt\n    verifiedByBarcode\n    comment\n  }\n": types.AdministrationFieldsFragmentDoc,
    "\n  mutation PrintCode($kind: BarcodeLabelKind!, $patientId: Long!, $date: Date!, $taskIds: [Long!]) {\n    printLabels(kind: $kind, patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        code\n      }\n    }\n  }\n": types.PrintCodeDocument,
    "\n  query PerformerVerification {\n    home {\n      staff {\n        performerVerifiedAt\n      }\n    }\n  }\n": types.PerformerVerificationDocument,
    "\n  mutation VerifyPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n": types.VerifyPerformerDocument,
    "\n  query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {\n    verifyAdministration(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n": types.VerifyAdministrationDocument,
    "\n  mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {\n    administer(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n": types.AdministerDocument,
    "\n  query AiRemaining {\n    aiRemaining {\n      function\n      remaining\n    }\n  }\n": types.AiRemainingDocument,
    "\n  fragment AccidentChargeFields on AccidentCharge {\n    method\n    payer\n    copayment\n    amounts {\n      technical\n      medicine\n      examination\n      other\n      total\n    }\n  }\n": types.AccidentChargeFieldsFragmentDoc,
    "\n  query AccidentFeeItemsOn($on: Date!) {\n    accidentFeeItems(on: $on) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n    }\n  }\n": types.AccidentFeeItemsOnDocument,
    "\n  query AccountingSets($patientId: Long!, $on: Date!) {\n    orderSets(kind: \"会計\", patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        name\n        accountingScope\n      }\n      items {\n        displayName\n      }\n    }\n  }\n": types.AccountingSetsDocument,
    "\n  query AccountingItemsOfSet($id: Long!, $on: Date!) {\n    accountingItemsOfSet(orderSetId: $id, on: $on) {\n      procedureCode\n      medicineCode\n      equipmentCode\n      nonInsuredServiceId\n      quantity\n    }\n  }\n": types.AccountingItemsOfSetDocument,
    "\n  fragment ItemFields on CalculationItemView {\n    code\n    name\n    feeAmount\n    isExcluded\n    item {\n      id\n      quantity\n      commentMasterId\n      commentValue\n      medicalProcedureMasterId\n      bundledBy\n      ratePercent\n      specialCharge\n      origin\n      mealFeeId\n      accidentFeeItemId\n      statementColumn\n      isColumnManual\n    }\n  }\n": types.ItemFieldsFragmentDoc,
    "\n  fragment UnitFields on CalculationUnitView {\n    insuranceName\n    isCommentOnly\n    orderId\n    totalPoints\n    unit {\n      id\n      categoryCode\n      claimType\n      insuranceCombinationId\n      departmentId\n      isAutoCalculated\n      accidentSite\n      points\n      feeAmount\n      times\n    }\n    items {\n      ...ItemFields\n    }\n  }\n": types.UnitFieldsFragmentDoc,
    "\n  fragment ProblemFields on AccountingProblemReport {\n    id\n    severity\n    message\n    isDismissed\n    serviceDate\n    hintKey\n  }\n": types.ProblemFieldsFragmentDoc,
    "\n  fragment InvoiceFields on InvoiceView {\n    amount\n    paidAmount\n    insurerPaidAmount\n    balance\n    balanceKind\n    invoice {\n      id\n      patientId\n      status\n      issuedOn\n      excludedFromCollection\n      sessionAccountingId\n      costCalendarId\n      accidentStatementId\n      overriddenAmount\n      overriddenMealAmount\n      discountAmount\n    }\n  }\n": types.InvoiceFieldsFragmentDoc,
    "\n  fragment RevisionFields on AccountingRevisionView {\n    staffName\n    revision {\n      id\n      editedAt\n      trigger\n      pointDifference\n    }\n  }\n": types.RevisionFieldsFragmentDoc,
    "\n  query BillingCombinations($patientId: Long!, $on: Date) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n      patientHealthInsuranceId\n      patientAccidentInsuranceId\n      patientTrafficAccidentId\n    }\n  }\n": types.BillingCombinationsDocument,
    "\n  query InvoiceBatch($id: Long!) {\n    invoiceBatch(id: $id) {\n      succeeded\n      failed\n      remaining\n      batch {\n        id\n        kind\n        status\n      }\n      lines {\n        item {\n          id\n          result\n          errorMessage\n        }\n        patient {\n          name\n        }\n        yearMonth\n      }\n    }\n  }\n": types.InvoiceBatchDocument,
    "\n  mutation StopInvoiceBatch($id: Long!) {\n    stopInvoiceBatch(id: $id) {\n      remaining\n    }\n  }\n": types.StopInvoiceBatchDocument,
    "\n  query ConsentChoices($patientId: Long!, $on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      priceWithTax\n      selectiveKind\n      needsConsent\n    }\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        name\n      }\n      room {\n        name\n      }\n    }\n  }\n": types.ConsentChoicesDocument,
    "\n  query UninsuredChargeCheck($input: UninsuredExplanationInput!) {\n    uninsuredChargeCheck(input: $input) {\n      service {\n        id\n        name\n      }\n      canCollect\n      reasons\n      explanation\n    }\n  }\n": types.UninsuredChargeCheckDocument,
    "\n  mutation ExplainUninsuredCharges($input: UninsuredExplanationInput!) {\n    explainUninsuredCharges(input: $input) {\n      state\n    }\n  }\n": types.ExplainUninsuredChargesDocument,
    "\n  query UninsuredConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      serviceName\n      roomName\n      explainedByName\n      state\n      consent {\n        id\n        amount\n        explainedAt\n        consentedOn\n        revokedOn\n        notCollectedReason\n      }\n    }\n  }\n": types.UninsuredConsentsDocument,
    "\n  query UninsuredConsentForm($ids: [Long!]!) {\n    uninsuredConsentForm(ids: $ids)\n  }\n": types.UninsuredConsentFormDocument,
    "\n  mutation RecordUninsuredConsent($ids: [Long!]!, $fileId: Long!, $consentedOn: Date) {\n    recordUninsuredConsent(ids: $ids, patientFileId: $fileId, consentedOn: $consentedOn) {\n      state\n    }\n  }\n": types.RecordUninsuredConsentDocument,
    "\n  mutation DeclineUninsuredConsent($ids: [Long!]!, $reason: String!) {\n    declineUninsuredConsent(ids: $ids, reason: $reason) {\n      state\n    }\n  }\n": types.DeclineUninsuredConsentDocument,
    "\n  mutation RevokeUninsuredConsent($id: Long!, $revokedOn: Date) {\n    revokeUninsuredConsent(id: $id, revokedOn: $revokedOn) {\n      state\n    }\n  }\n": types.RevokeUninsuredConsentDocument,
    "\n  fragment DocumentHeader on DocumentHeader {\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    visitedOn\n    doctorName\n  }\n": types.DocumentHeaderFragmentDoc,
    "\n  fragment PrivateLines on PrivateLine {\n    name\n    amount\n    taxAmount\n  }\n": types.PrivateLinesFragmentDoc,
    "\n  fragment MedicineLines on MedicineDocument {\n    header {\n      ...DocumentHeader\n    }\n    medicines {\n      name\n      dose\n      usage\n      amount\n      comment\n    }\n  }\n": types.MedicineLinesFragmentDoc,
    "\n  query OutpatientDocuments($sessionId: Long!, $kinds: [OutpatientDocumentKind!]) {\n    outpatientDocuments(sessionId: $sessionId, kinds: $kinds) {\n      receipt {\n        header {\n          ...DocumentHeader\n        }\n        issuedOn\n        charges {\n          insuranceName\n          points\n          burdenRate\n          amount\n          yenPerPoint\n          accident {\n            __typename\n          }\n        }\n        sections {\n          section\n          points\n        }\n        totalPoints\n        insuranceAmount\n        privateLines {\n          ...PrivateLines\n        }\n        discountAmount\n        totalAmount\n        paidAmount\n        balance\n        balanceKind\n        paidAt\n      }\n      statement {\n        header {\n          ...DocumentHeader\n        }\n        lines {\n          section\n          names\n          points\n          times\n        }\n        totalPoints\n        privateLines {\n          ...PrivateLines\n        }\n        insuranceAmount\n      }\n      prescriptions {\n        ...PrescriptionSheet\n      }\n      medicineInformation {\n        ...MedicineLines\n      }\n      medicineNotebook {\n        ...MedicineLines\n      }\n    }\n  }\n": types.OutpatientDocumentsDocument,
    "\n  fragment InpatientDocument on InpatientInvoiceDocument {\n    invoiceId\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    departmentName\n    yearMonth\n    from\n    to\n    issuedOn\n    charges {\n      insuranceName\n      points\n      burdenRate\n      insuranceAmount\n      yenPerPoint\n      accident {\n        __typename\n      }\n    }\n    sections {\n      section\n      points\n    }\n    totalPoints\n    insuranceAmount\n    mealAmount\n    privateLines {\n      ...PrivateLines\n    }\n    discountAmount\n    totalAmount\n  }\n": types.InpatientDocumentFragmentDoc,
    "\n  query InpatientReceipt($paymentId: Long!) {\n    inpatientReceipt(paymentId: $paymentId) {\n      invoice {\n        ...InpatientDocument\n      }\n      methodName\n      paidAt\n      receivedAmount\n      paidAmount\n      balance\n      balanceKind\n    }\n  }\n": types.InpatientReceiptDocument,
    "\n  query AccidentReceipt($paymentId: Long!) {\n    accidentInvoiceReceipt(paymentId: $paymentId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      issuedOn\n      periodStart\n      periodEnd\n      lines {\n        name\n        amount\n      }\n      discountAmount\n      totalAmount\n      receivedAmount\n      methodName\n      paidAt\n      balance\n      balanceKind\n    }\n  }\n": types.AccidentReceiptDocument,
    "\n  query SettlementReceipt($id: Long!) {\n    settlementReceipt(id: $id) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      methodName\n      settlement {\n        totalAmount\n        settledAt\n        periodFrom\n        periodTo\n      }\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          amount\n        }\n      }\n    }\n  }\n": types.SettlementReceiptDocument,
    "\n  query ExportInvoiceBalances($scope: CollectionScope!, $from: Date!, $to: Date!) {\n    exportInvoiceBalances(scope: $scope, from: $from, to: $to)\n  }\n": types.ExportInvoiceBalancesDocument,
    "\n  query InpatientCollections($yearMonth: String!) {\n    inpatientCollections(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n        hospitalizationId\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.InpatientCollectionsDocument,
    "\n  mutation StartPaymentBatch($invoiceIds: [Long!]!, $paymentMethodId: Long) {\n    startInpatientPaymentBatch(invoiceIds: $invoiceIds, paymentMethodId: $paymentMethodId) {\n      batch {\n        id\n      }\n    }\n  }\n": types.StartPaymentBatchDocument,
    "\n  query PendingMachinePayments {\n    pendingMachinePayments {\n      sentAmount\n      sentAt\n      paidAmount\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.PendingMachinePaymentsDocument,
    "\n  mutation HandleOrderCost($accountingId: Long!, $orderId: Long!, $resolution: CostSyncConflictResolution!) {\n    handleOrderCost(sessionAccountingId: $accountingId, orderId: $orderId, resolution: $resolution) {\n      canConfirm\n    }\n  }\n": types.HandleOrderCostDocument,
    "\n  query OutpatientBillings($from: Date!, $to: Date!) {\n    outpatientBillings(from: $from, to: $to) {\n      state\n      redProblems\n      accounting {\n        id\n      }\n      session {\n        id\n        scheduledAt\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.OutpatientBillingsDocument,
    "\n  query InvoiceSessions($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      invoice {\n        invoice {\n          id\n        }\n      }\n      session {\n        id\n        scheduledAt\n      }\n    }\n  }\n": types.InvoiceSessionsDocument,
    "\n  query SessionAccounting($sessionId: Long!) {\n    sessionAccounting(sessionId: $sessionId) {\n      canConfirm\n      totalPoints\n      insuranceAmount\n      privateAmount\n      patientAmount\n      accounting {\n        id\n        status\n        visitKind\n      }\n      session {\n        id\n        status\n        scheduledAt\n        doctorId\n        patientId\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        points\n        amount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      specialCharges {\n        kind\n        medicineNames\n        total\n      }\n      units {\n        ...UnitFields\n      }\n      unimportedOrders {\n        orderId\n        kind\n        reason\n        isOtherDepartment\n      }\n      conflicts {\n        orderId\n        kind\n        isCanceled\n        conflict {\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n    outpatientRecord(sessionId: $sessionId) {\n      record {\n        id\n        content\n      }\n    }\n  }\n": types.SessionAccountingDocument,
    "\n  query AccountingRevisions($accountingId: Long!) {\n    accountingRevisions(sessionAccountingId: $accountingId) {\n      ...RevisionFields\n    }\n  }\n": types.AccountingRevisionsDocument,
    "\n  mutation OpenSessionAccounting($sessionId: Long!) {\n    openSessionAccounting(sessionId: $sessionId) {\n      canConfirm\n    }\n  }\n": types.OpenSessionAccountingDocument,
    "\n  mutation AddCalculationUnit($accountingId: Long!, $input: CalculationUnitInput!) {\n    addCalculationUnit(sessionAccountingId: $accountingId, input: $input) {\n      canConfirm\n    }\n  }\n": types.AddCalculationUnitDocument,
    "\n  mutation UpdateCalculationUnit($id: Long!, $input: CalculationUnitChangeInput!) {\n    updateCalculationUnit(calculationUnitId: $id, input: $input) {\n      canConfirm\n    }\n  }\n": types.UpdateCalculationUnitDocument,
    "\n  mutation UpdateCalculationItem($id: Long!, $quantity: Decimal, $commentValue: String, $removesRate: Boolean) {\n    updateCalculationItem(\n      calculationItemId: $id\n      quantity: $quantity\n      commentValue: $commentValue\n      removesRate: $removesRate\n    ) {\n      canConfirm\n    }\n  }\n": types.UpdateCalculationItemDocument,
    "\n  mutation RemoveCalculationItems($ids: [Long!]!) {\n    removeCalculationItems(calculationItemIds: $ids) {\n      canConfirm\n    }\n  }\n": types.RemoveCalculationItemsDocument,
    "\n  mutation ChangeVisitKind($accountingId: Long!, $visitKind: SessionAccountingVisitKind!) {\n    changeVisitKind(sessionAccountingId: $accountingId, visitKind: $visitKind) {\n      canConfirm\n    }\n  }\n": types.ChangeVisitKindDocument,
    "\n  mutation ReimportSessionAccounting($accountingId: Long!) {\n    reimportSessionAccounting(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n": types.ReimportSessionAccountingDocument,
    "\n  mutation ConfirmSessionAccounting($accountingId: Long!, $overriddenAmount: Decimal, $usesCalculatedAmount: Boolean) {\n    confirmSessionAccounting(\n      sessionAccountingId: $accountingId\n      overriddenAmount: $overriddenAmount\n      usesCalculatedAmount: $usesCalculatedAmount\n    ) {\n      difference\n      sessionAccounting {\n        invoice {\n          invoice {\n            id\n          }\n        }\n      }\n    }\n  }\n": types.ConfirmSessionAccountingDocument,
    "\n  mutation CancelAccountingConfirmation($accountingId: Long!) {\n    cancelAccountingConfirmation(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n": types.CancelAccountingConfirmationDocument,
    "\n  query BillingVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientAccountings(patientId: $patientId, after: $after) {\n      hasMore\n      accountings {\n        session {\n          id\n          scheduledAt\n          status\n          visitPurposeId\n        }\n        totalPoints\n        accounting {\n          status\n        }\n        invoice {\n          ...InvoiceFields\n        }\n      }\n    }\n  }\n": types.BillingVisitsDocument,
    "\n  query BillingStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n      }\n    }\n  }\n": types.BillingStaysDocument,
    "\n  query StayMonths($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n  }\n": types.StayMonthsDocument,
    "\n  query PatientInvoices($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      calendar {\n        id\n      }\n      accidentStatement {\n        id\n        periodStart\n        periodEnd\n        scope\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.PatientInvoicesDocument,
    "\n  query InvoicePayments($invoiceId: Long!) {\n    invoicePayments(invoiceId: $invoiceId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      invoice {\n        ...InvoiceFields\n        specialCharges {\n          id\n          kind\n          amount\n          taxAmount\n        }\n      }\n      insuranceAmount\n      mealAmount\n      privateAmount\n      allocation {\n        insuranceUnpaid\n        privateUnpaid\n      }\n      payments {\n        methodName\n        receiverName\n        isCanceled\n        payment {\n          id\n          amount\n          paidAt\n          paymentMethodId\n          batchSettlementId\n          canceledPaymentId\n          receivedBy\n        }\n      }\n      pastUnpaid\n      pastOverpaid\n      defaultPaymentMethodId\n    }\n  }\n": types.InvoicePaymentsDocument,
    "\n  mutation RegisterPayment($invoiceId: Long!, $input: PaymentInput!) {\n    registerPayment(invoiceId: $invoiceId, input: $input) {\n      pastUnpaid\n    }\n  }\n": types.RegisterPaymentDocument,
    "\n  mutation UpdatePayment($id: Long!, $input: PaymentInput!) {\n    updatePayment(paymentId: $id, input: $input) {\n      pastUnpaid\n    }\n  }\n": types.UpdatePaymentDocument,
    "\n  mutation CancelPayment($id: Long!) {\n    cancelPayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n": types.CancelPaymentDocument,
    "\n  mutation DeletePayment($id: Long!) {\n    deletePayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n": types.DeletePaymentDocument,
    "\n  mutation SetInvoiceDiscount($invoiceId: Long!, $amount: Decimal!) {\n    setInvoiceDiscount(invoiceId: $invoiceId, amount: $amount) {\n      pastUnpaid\n    }\n  }\n": types.SetInvoiceDiscountDocument,
    "\n  mutation SendToPaymentMachine($invoiceId: Long!) {\n    sendToPaymentMachine(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n": types.SendToPaymentMachineDocument,
    "\n  mutation PayAtSimulatedMachine($invoiceId: Long!) {\n    payAtSimulatedMachine(invoiceId: $invoiceId)\n  }\n": types.PayAtSimulatedMachineDocument,
    "\n  mutation ReceivePaymentMachineResult($invoiceId: Long!) {\n    receivePaymentMachineResult(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n": types.ReceivePaymentMachineResultDocument,
    "\n  mutation SetInvoiceExcluded($invoiceId: Long!, $isExcluded: Boolean!) {\n    setInvoiceExcludedFromCollection(invoiceId: $invoiceId, isExcluded: $isExcluded) {\n      pastUnpaid\n    }\n  }\n": types.SetInvoiceExcludedDocument,
    "\n  query PaymentMethods {\n    paymentMethods {\n      id\n      name\n    }\n  }\n": types.PaymentMethodsDocument,
    "\n  mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {\n    dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {\n      id\n    }\n  }\n": types.DismissProblemDocument,
    "\n  query BatchSettlements($patientId: Long!) {\n    batchSettlements(patientId: $patientId) {\n      id\n      periodFrom\n      periodTo\n      settledAt\n      canceledAt\n      totalAmount\n    }\n  }\n": types.BatchSettlementsDocument,
    "\n  query SettlementCandidates($patientId: Long!, $from: Date!, $to: Date!) {\n    settlementCandidates(patientId: $patientId, from: $from, to: $to) {\n      totalAmount\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          balance\n        }\n      }\n      excluded {\n        sessionId\n        visitedOn\n        amount\n        reason\n      }\n    }\n  }\n": types.SettlementCandidatesDocument,
    "\n  mutation SettleInvoices($patientId: Long!, $from: Date!, $to: Date!, $methodId: Long!, $total: Decimal!) {\n    settleInvoices(patientId: $patientId, from: $from, to: $to, paymentMethodId: $methodId, confirmedTotal: $total) {\n      settlement {\n        id\n      }\n    }\n  }\n": types.SettleInvoicesDocument,
    "\n  mutation CancelBatchSettlement($id: Long!) {\n    cancelBatchSettlement(id: $id) {\n      id\n    }\n  }\n": types.CancelBatchSettlementDocument,
    "\n  query TravelInsuranceStatement($sessionId: Long!) {\n    travelInsuranceStatement(sessionId: $sessionId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      romanName\n      officialName\n      birthDate\n      visitedOn\n      issuedOn\n      lines {\n        section\n        sectionInEnglish\n        amount\n      }\n      diseaseNames\n      totalAmount\n      paidAmount\n    }\n  }\n": types.TravelInsuranceStatementDocument,
    "\n  mutation SaveTravelInsuranceStatement($sessionId: Long!) {\n    saveTravelInsuranceStatement(sessionId: $sessionId) {\n      id\n    }\n  }\n": types.SaveTravelInsuranceStatementDocument,
    "\n  mutation ChangeStatementColumn($itemId: Long!, $column: StatementColumn) {\n    changeStatementColumn(calculationItemId: $itemId, column: $column)\n  }\n": types.ChangeStatementColumnDocument,
    "\n  query PatientCalendar($patientId: Long!, $from: Date!, $to: Date!) {\n    patientCalendar(patientId: $patientId, from: $from, to: $to) {\n      undatedOrderCount\n      days {\n        date\n        dayNumber\n      }\n      rows {\n        doctorName\n        startDate\n        endDate\n        isOpenEnded\n        order {\n          id\n          kind\n          status\n          startDate\n          endDate\n          note\n        }\n        rp {\n          ...RpFields\n        }\n        content {\n          ...OrderContentFields\n        }\n        doses {\n          status\n          performerName\n          task {\n            ...TaskFields\n          }\n          record {\n            ...AdministrationFields\n          }\n        }\n      }\n      receptions {\n        orderId\n        reception {\n          id\n          performedAt\n        }\n      }\n      rehabilitations {\n        record {\n          id\n          orderId\n          startedAt\n          isDeleted\n        }\n      }\n      documents {\n        typeName\n        authorName\n        document {\n          id\n          performedAt\n          content\n        }\n      }\n      measurements {\n        categoryName\n        item {\n          id\n          name\n          unit\n          inputType\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        values {\n          measurementRecordId\n          recordedAt\n          recordedByName\n          value\n          abnormalFlag\n          memo\n        }\n      }\n      labTestResults {\n        name\n        rows {\n          labTest {\n            id\n            name\n            unit\n          }\n          cells {\n            orderId\n            testedOn\n            result {\n              value\n              abnormalFlag\n            }\n          }\n        }\n      }\n      latestBefore {\n        subject\n        name\n        date\n      }\n    }\n  }\n": types.PatientCalendarDocument,
    "\n  query AccidentInsuranceMonths($patientId: Long!) {\n    accidentInsuranceMonths(patientId: $patientId) {\n      insurance {\n        id\n        injuredOn\n      }\n      months {\n        id\n        yearMonth\n        scope\n        outcome\n        newOrContinued\n        periodStart\n        periodEnd\n        actualDays\n        claimCount\n      }\n    }\n  }\n": types.AccidentInsuranceMonthsDocument,
    "\n  query SuggestAccidentMonth($id: Long!, $scope: AccidentInsuranceMonthScope, $yearMonth: String!) {\n    suggestAccidentInsuranceMonth(accidentInsuranceId: $id, scope: $scope, yearMonth: $yearMonth) {\n      outcome\n      newOrContinued\n      periodStart\n      periodEnd\n      claimCount\n    }\n  }\n": types.SuggestAccidentMonthDocument,
    "\n  mutation SaveAccidentMonth($id: Long!, $input: AccidentMonthInput!) {\n    saveAccidentInsuranceMonth(accidentInsuranceId: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveAccidentMonthDocument,
    "\n  mutation DecideAdjustment($id: Long!, $decision: ReviewAdjustmentDecision!, $reason: String) {\n    decideReviewAdjustment(id: $id, decision: $decision, reason: $reason) {\n      isProcessed\n    }\n  }\n": types.DecideAdjustmentDocument,
    "\n  mutation ConfirmReviewedInsurer($id: Long!, $input: InsurerConfirmationInput) {\n    confirmReviewedInsurer(id: $id, input: $input) {\n      isProcessed\n    }\n  }\n": types.ConfirmReviewedInsurerDocument,
    "\n  query ReviewMatchCandidates($id: Long!) {\n    reviewMatchCandidates(adjustmentId: $id) {\n      insuranceName\n      patient {\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        totalPoints\n      }\n    }\n  }\n": types.ReviewMatchCandidatesDocument,
    "\n  mutation MatchReviewAdjustment($id: Long!, $receiptId: Long!) {\n    matchReviewAdjustment(id: $id, receiptId: $receiptId) {\n      isProcessed\n    }\n  }\n": types.MatchReviewAdjustmentDocument,
    "\n  fragment ClaimFileFields on ClaimFileView {\n    deadline\n    file {\n      id\n      payer\n      purpose\n      scope\n      status\n      fileName\n      storageKey\n      laborOffice\n      receiptCount\n      totalPoints\n      generatedAt\n      submittedAt\n      resultMessage\n      returnFileId\n    }\n    problems {\n      isExcluded\n      patient {\n        id\n        patientNumber\n        name\n      }\n      error {\n        id\n        kind\n        message\n      }\n    }\n  }\n": types.ClaimFileFieldsFragmentDoc,
    "\n  query ClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      ...ClaimFileFields\n    }\n  }\n": types.ClaimFilesDocument,
    "\n  query MonthReceipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        patient {\n          id\n        }\n        receipt {\n          id\n          status\n        }\n      }\n    }\n  }\n": types.MonthReceiptsDocument,
    "\n  mutation StartClaimFile(\n    $claimMonth: String!\n    $payer: UkeFilePayer!\n    $purpose: UkeFilePurpose!\n    $scope: UkeFileScope\n  ) {\n    startClaimFile(claimMonth: $claimMonth, payer: $payer, purpose: $purpose, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n": types.StartClaimFileDocument,
    "\n  mutation StartAccidentClaimFiles($claimMonth: String!, $scope: UkeFileScope) {\n    startAccidentClaimFiles(claimMonth: $claimMonth, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n": types.StartAccidentClaimFilesDocument,
    "\n  mutation SubmitClaimFile($id: Long!) {\n    submitClaimFile(id: $id) {\n      deadline\n    }\n  }\n": types.SubmitClaimFileDocument,
    "\n  mutation ConfirmClaimFile($id: Long!) {\n    confirmClaimFile(id: $id) {\n      deadline\n    }\n  }\n": types.ConfirmClaimFileDocument,
    "\n  query Receipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        ...ReceiptFields\n      }\n      otherProblems {\n        patient {\n          id\n          name\n        }\n        problem {\n          ...ReceiptProblemFields\n        }\n      }\n    }\n    heldReceipts {\n      ...ReceiptFields\n    }\n  }\n": types.ReceiptsDocument,
    "\n  mutation OpenReceipts($claimMonth: String!) {\n    openReceipts(claimMonth: $claimMonth) {\n      claimMonth\n    }\n  }\n": types.OpenReceiptsDocument,
    "\n  mutation ReleaseReceipt($id: Long!, $claimMonth: String!, $insuranceConfirmed: Boolean) {\n    releaseReceipt(id: $id, claimMonth: $claimMonth, insuranceConfirmed: $insuranceConfirmed) {\n      claimMonth\n    }\n  }\n": types.ReleaseReceiptDocument,
    "\n  query SpecialNoteCodes {\n    specialNoteCodes {\n      label\n    }\n  }\n": types.SpecialNoteCodesDocument,
    "\n  mutation RegisterReceiptRemark($patientId: Long!, $input: ReceiptRemarkInput!) {\n    registerReceiptRemark(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RegisterReceiptRemarkDocument,
    "\n  mutation UpdateReceiptRemark($id: Long!, $input: ReceiptRemarkInput!) {\n    updateReceiptRemark(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateReceiptRemarkDocument,
    "\n  mutation RegisterSymptomDescriptions($patientId: Long!, $input: SymptomDescriptionInput!) {\n    registerSymptomDescriptions(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RegisterSymptomDescriptionsDocument,
    "\n  mutation UpdateSymptomDescriptions($id: Long!, $input: SymptomDescriptionInput!) {\n    updateSymptomDescriptions(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateSymptomDescriptionsDocument,
    "\n  mutation RegisterSpecialNote($patientId: Long!, $input: SpecialNoteInput!) {\n    registerSpecialNote(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RegisterSpecialNoteDocument,
    "\n  mutation UpdateSpecialNote($id: Long!, $input: SpecialNoteInput!) {\n    updateSpecialNote(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateSpecialNoteDocument,
    "\n  fragment AdjustmentFields on ReviewAdjustmentView {\n    doctorName\n    adjustment {\n      id\n      decision\n      itemName\n      pointDifference\n      reason\n      reasonCode\n      receiptId\n    }\n    insurer {\n      currentInsurerNumber\n      insurerNumber\n      symbol\n      number\n      validFrom\n      isConfirmed\n    }\n    request {\n      ...RequestFields\n    }\n  }\n": types.AdjustmentFieldsFragmentDoc,
    "\n  fragment NoticeFields on ReviewNoticeView {\n    isProcessed\n    notice {\n      id\n      kind\n      claimMonth\n      payer\n      receivedAt\n      paidAmount\n    }\n    receipts {\n      patientName\n      patientNumber\n      treatmentMonth\n      scope\n      claimedPoints\n      receivablePoints\n      receivableAmount\n      patient {\n        id\n      }\n      receipt {\n        id\n      }\n      adjustments {\n        ...AdjustmentFields\n      }\n    }\n  }\n": types.NoticeFieldsFragmentDoc,
    "\n  query ReviewNotices($from: String!, $to: String!) {\n    reviewNotices(from: $from, to: $to) {\n      ...NoticeFields\n    }\n  }\n": types.ReviewNoticesDocument,
    "\n  query AvailableReviewNotices {\n    availableReviewNotices {\n      id\n      fileName\n      kind\n      payer\n      claimMonth\n    }\n  }\n": types.AvailableReviewNoticesDocument,
    "\n  mutation DownloadReviewNotice($id: Long!) {\n    downloadReviewNotice(id: $id) {\n      storageKey\n    }\n  }\n": types.DownloadReviewNoticeDocument,
    "\n  mutation ImportReviewNotice($storageKey: String!) {\n    importReviewNotice(storageKey: $storageKey) {\n      isProcessed\n    }\n  }\n": types.ImportReviewNoticeDocument,
    "\n  fragment RequestFields on ReassessmentRequest {\n    id\n    kind\n    status\n    reason\n    result\n    submittedOn\n  }\n": types.RequestFieldsFragmentDoc,
    "\n  mutation SubmitReassessment($requestId: Long!) {\n    submitReassessment(requestId: $requestId) {\n      request {\n        id\n      }\n    }\n  }\n": types.SubmitReassessmentDocument,
    "\n  mutation RecordReassessment($requestId: Long!, $result: ReassessmentRequestResult!) {\n    recordReassessmentResult(requestId: $requestId, result: $result) {\n      id\n    }\n  }\n": types.RecordReassessmentDocument,
    "\n  query ReassessmentDocument($requestId: Long!) {\n    reassessmentDocument(requestId: $requestId) {\n      claimMonth\n      insurerNumber\n      itemName\n      payer\n      pointDifference\n      reviewReason\n      institution {\n        name\n        institutionCode\n        address\n        phoneNumber\n      }\n      patient {\n        name\n        patientNumber\n      }\n      receipt {\n        treatmentMonth\n        scope\n        totalPoints\n      }\n      request {\n        kind\n        reason\n        submittedOn\n      }\n    }\n  }\n": types.ReassessmentDocumentDocument,
    "\n  query ReceiptPreview($id: Long!, $patientId: Long!, $purpose: UkeFilePurpose!) {\n    receiptPreview(id: $id, purpose: $purpose) {\n      canBeClaimed\n      problems {\n        ...ReceiptProblemFields\n      }\n      outsidePrescriptions {\n        orderId\n        issuedOn\n        rps {\n          rp {\n            id\n          }\n          items {\n            name\n          }\n        }\n      }\n      content {\n        patientName\n        totalPoints\n        dpcPoints\n        burdenRate\n        specialNotes\n        institution {\n          name\n          institutionCode\n        }\n        patient {\n          birthDate\n          sex\n        }\n        insurance {\n          insurerNumber\n          symbol\n          number\n          relationship\n        }\n        subsidies {\n          subsidy {\n            id\n            payerNumber\n            recipientNumber\n          }\n          system {\n            name\n          }\n        }\n        diseases {\n          disease {\n            id\n            displayName\n            isMain\n            startDate\n            outcome\n          }\n        }\n        lines {\n          categoryCode\n          points\n          times\n          items {\n            code\n            name\n            quantity\n            isComment\n            isCombined\n            commentValue\n          }\n        }\n        meals {\n          name\n          count\n          amount\n        }\n        remarks {\n          id\n          text\n          commentMasterId\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n          orderId\n          hospitalizationId\n        }\n        symptomDescriptions {\n          id\n          category\n          text\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n        }\n      }\n    }\n    receiptSpecialNotes(patientId: $patientId) {\n      id\n      code\n      startDate\n      endDate\n    }\n  }\n": types.ReceiptPreviewDocument,
    "\n  mutation RemoveReceiptRemark($id: Long!) {\n    removeReceiptRemark(id: $id)\n  }\n": types.RemoveReceiptRemarkDocument,
    "\n  mutation RemoveSymptomDescriptions($id: Long!) {\n    removeSymptomDescriptions(id: $id)\n  }\n": types.RemoveSymptomDescriptionsDocument,
    "\n  mutation RemoveSpecialNote($id: Long!) {\n    removeSpecialNote(id: $id)\n  }\n": types.RemoveSpecialNoteDocument,
    "\n  fragment ReceiptProblemFields on ReceiptProblem {\n    kind\n    message\n    blocksClaim\n  }\n": types.ReceiptProblemFieldsFragmentDoc,
    "\n  fragment ReceiptFields on ReceiptView {\n    claimMonth\n    insuranceName\n    payer\n    specialNotes\n    patient {\n      id\n      patientNumber\n      name\n      kana\n    }\n    problems {\n      ...ReceiptProblemFields\n    }\n    receipt {\n      id\n      scope\n      status\n      treatmentMonth\n      periodStart\n      periodEnd\n      actualDays\n      totalPoints\n      insuranceCombinationId\n    }\n  }\n": types.ReceiptFieldsFragmentDoc,
    "\n  mutation HoldReceipt($id: Long!) {\n    holdReceipt(id: $id) {\n      claimMonth\n    }\n  }\n": types.HoldReceiptDocument,
    "\n  query ReturnFiles($from: String!, $to: String!) {\n    returnFiles(from: $from, to: $to) {\n      notice\n      file {\n        id\n        kind\n        payer\n        processedMonth\n        uploadedAt\n        submittedAt\n      }\n      receipts {\n        receiptNumber\n        patientName\n        scope\n        state\n        treatmentMonth\n        patient {\n          id\n          patientNumber\n        }\n        receipt {\n          id\n          status\n        }\n        reasons {\n          id\n          code\n          reason\n          isFixed\n        }\n      }\n    }\n  }\n": types.ReturnFilesDocument,
    "\n  query AvailableReturnFiles {\n    availableReturnFiles {\n      id\n      fileName\n      kind\n      payer\n      processedOn\n      downloadableUntil\n    }\n  }\n": types.AvailableReturnFilesDocument,
    "\n  mutation DownloadReturnFile($id: Long!) {\n    downloadReturnFile(id: $id) {\n      storageKey\n    }\n  }\n": types.DownloadReturnFileDocument,
    "\n  mutation ImportReturnFile($storageKey: String!) {\n    importReturnFile(storageKey: $storageKey) {\n      file {\n        id\n      }\n    }\n  }\n": types.ImportReturnFileDocument,
    "\n  mutation MarkReturnReason($id: Long!, $isFixed: Boolean!) {\n    markReturnReason(id: $id, isFixed: $isFixed) {\n      notice\n    }\n  }\n": types.MarkReturnReasonDocument,
    "\n  mutation CreateReclaimFile($id: Long!, $claimMonth: String!) {\n    createReclaimFile(returnFileId: $id, claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n      }\n    }\n  }\n": types.CreateReclaimFileDocument,
    "\n  fragment StatisticFields on ReviewStatistic {\n    code\n    name\n    count\n    reducedPoints\n  }\n": types.StatisticFieldsFragmentDoc,
    "\n  query ReviewStatistics($from: String!, $to: String!) {\n    reviewStatistics(from: $from, to: $to) {\n      totalCount\n      totalReducedPoints\n      byItem {\n        ...StatisticFields\n      }\n      byReason {\n        ...StatisticFields\n      }\n      byDoctor {\n        ...StatisticFields\n      }\n    }\n  }\n": types.ReviewStatisticsDocument,
    "\n  query ClaimWithdrawals($statuses: [ReassessmentRequestStatus!], $month: String) {\n    claimWithdrawals(statuses: $statuses, treatmentMonth: $month) {\n      claimMonth\n      payer\n      patient {\n        id\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        treatmentMonth\n        scope\n      }\n      request {\n        ...RequestFields\n      }\n    }\n  }\n": types.ClaimWithdrawalsDocument,
    "\n  mutation CreateClaimWithdrawal($receiptId: Long!, $reason: String!) {\n    createClaimWithdrawal(receiptId: $receiptId, reason: $reason) {\n      id\n    }\n  }\n": types.CreateClaimWithdrawalDocument,
    "\n  mutation FinishConsultation($sessionId: Long!) {\n    finishConsultation(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n": types.FinishConsultationDocument,
    "\n  query OlderRecords($sessionId: Long!, $before: DateTime!) {\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n": types.OlderRecordsDocument,
    "\n  mutation QuoteRecord($sessionId: Long!, $documentId: Long!) {\n    quoteRecord(sessionId: $sessionId, clinicalDocumentId: $documentId) {\n      id\n    }\n  }\n": types.QuoteRecordDocument,
    "\n  mutation CopyOrder($orderId: Long!, $header: OrderHeaderInput!) {\n    copyOrder(orderId: $orderId, header: $header) {\n      doctorName\n    }\n  }\n": types.CopyOrderDocument,
    "\n  query SinceLast($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          testedOn\n          result {\n            value\n            abnormalFlag\n          }\n        }\n      }\n    }\n    measurementCategories {\n      items {\n        item {\n          id\n          name\n          unit\n        }\n      }\n    }\n    measurements(patientId: $patientId, from: $from, to: $to) {\n      record {\n        recordedAt\n      }\n      values {\n        measurementItemId\n        value\n        abnormalFlag\n      }\n    }\n  }\n": types.SinceLastDocument,
    "\n  query RecordTemplates {\n    recordTemplates {\n      id\n      name\n      content\n    }\n  }\n": types.RecordTemplatesDocument,
    "\n  mutation InsertRecordTemplate($sessionId: Long!, $id: Long!) {\n    insertRecordTemplate(sessionId: $sessionId, recordTemplateId: $id) {\n      id\n    }\n  }\n": types.InsertRecordTemplateDocument,
    "\n  fragment RecordDocument on ClinicalDocument {\n    id\n    content\n    status\n    patientId\n    authorId\n    performedAt\n    sessionId\n  }\n": types.RecordDocumentFragmentDoc,
    "\n  query OutpatientRecord($sessionId: Long!) {\n    outpatientRecord(sessionId: $sessionId) {\n      session {\n        id\n        status\n        patientId\n        doctorId\n        scheduledAt\n        patientMemo\n        visitPurposeId\n      }\n      record {\n        ...RecordDocument\n      }\n      pastRecords {\n        ...RecordDocument\n      }\n      editorName\n      isEditable\n      aiConfirmedBy\n    }\n  }\n": types.OutpatientRecordDocument,
    "\n  query OpenConfirmations {\n    confirmationRequests {\n      id\n      patientId\n      clinicalDocumentId\n      patientDiseaseId\n      requestedBy\n    }\n  }\n": types.OpenConfirmationsDocument,
    "\n  mutation OpenOutpatientRecord($sessionId: Long!) {\n    openOutpatientRecord(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n": types.OpenOutpatientRecordDocument,
    "\n  mutation CloseOutpatientRecord($sessionId: Long!) {\n    closeOutpatientRecord(sessionId: $sessionId)\n  }\n": types.CloseOutpatientRecordDocument,
    "\n  mutation KeepOutpatientRecordOpen($sessionId: Long!) {\n    keepOutpatientRecordOpen(sessionId: $sessionId)\n  }\n": types.KeepOutpatientRecordOpenDocument,
    "\n  mutation SaveOutpatientRecord($sessionId: Long!, $input: RecordInput!) {\n    saveOutpatientRecord(sessionId: $sessionId, input: $input) {\n      id\n    }\n  }\n": types.SaveOutpatientRecordDocument,
    "\n  query SearchDiseases($keyword: String!) {\n    searchDiseases(keyword: $keyword) {\n      code\n      name\n      icd10Code\n    }\n  }\n": types.SearchDiseasesDocument,
    "\n  query ComposeDisease($code: String!, $modifiers: [DiseaseModifierInput!], $isSuspected: Boolean) {\n    composeDisease(diseaseCode: $code, modifiers: $modifiers, isSuspected: $isSuspected) {\n      displayName\n      icd10Code\n    }\n  }\n": types.ComposeDiseaseDocument,
    "\n  mutation RegisterDisease($patientId: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    registerPatientDisease(patientId: $patientId, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n": types.RegisterDiseaseDocument,
    "\n  mutation UpdateDisease($id: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    updatePatientDisease(id: $id, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n": types.UpdateDiseaseDocument,
    "\n  query PatientDiseases($patientId: Long!) {\n    patientDiseases(patientId: $patientId) {\n      disease {\n        id\n        displayName\n        isMain\n        isSuspected\n        scope\n        startDate\n        endDate\n        outcome\n        status\n        dpcRole\n        insuranceCombinationId\n        showsOnReceipt\n        isForStatistics\n        isWorkRelated\n        managementFee\n        patientTrafficAccidentId\n      }\n      master {\n        code\n        name\n        icd10Code\n      }\n      modifiers {\n        modifierCode\n        name\n        position\n      }\n    }\n  }\n": types.PatientDiseasesDocument,
    "\n  query InsuranceCombinations($patientId: Long!, $on: Date!) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n    }\n  }\n": types.InsuranceCombinationsDocument,
    "\n  mutation UpdateDiseaseOutcomes($ids: [Long!]!, $outcome: PatientDiseaseOutcome!, $endDate: Date!, $doctorId: Long) {\n    updateDiseaseOutcomes(ids: $ids, outcome: $outcome, endDate: $endDate, doctorId: $doctorId) {\n      disease {\n        id\n      }\n    }\n  }\n": types.UpdateDiseaseOutcomesDocument,
    "\n  query CostEstimatePreview($sessionId: Long, $hospitalizationId: Long, $through: Date) {\n    previewCostEstimate(sessionId: $sessionId, hospitalizationId: $hospitalizationId, through: $through) {\n      hasJapaneseInsurance\n      insuranceName\n      yenPerPoint\n      points\n      calculatedAmount\n      burdenLimit\n      contents\n      problems\n    }\n  }\n": types.CostEstimatePreviewDocument,
    "\n  query CostEstimates($patientId: Long!) {\n    costEstimates(patientId: $patientId) {\n      estimate {\n        id\n        sessionId\n        hospitalizationId\n        lowAmount\n        highAmount\n        presentedBy\n        presentedAt\n        answer\n      }\n      currentAmount\n      isNearLimit\n    }\n  }\n": types.CostEstimatesDocument,
    "\n  mutation SaveCostEstimate($input: CostEstimateInput!) {\n    saveCostEstimate(input: $input) {\n      isNearLimit\n    }\n  }\n": types.SaveCostEstimateDocument,
    "\n  query SelfPayStandards {\n    selfPayStandards {\n      id\n      yenPerPoint\n      validFrom\n      validTo\n    }\n  }\n": types.SelfPayStandardsDocument,
    "\n  mutation SaveSelfPayStandard($id: Long, $input: SelfPayStandardInput!) {\n    saveSelfPayStandard(id: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveSelfPayStandardDocument,
    "\n  mutation DeleteSelfPayStandard($id: Long!) {\n    deleteSelfPayStandard(id: $id)\n  }\n": types.DeleteSelfPayStandardDocument,
    "\n  mutation SaveExplanation($id: Long!, $input: ExplanationAnswerInput!) {\n    saveExplanation(id: $id, input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n": types.SaveExplanationDocument,
    "\n  mutation DiscardExplanation($id: Long!) {\n    discardExplanation(id: $id)\n  }\n": types.DiscardExplanationDocument,
    "\n  mutation ConfirmExplanation($id: Long!) {\n    confirmExplanation(id: $id) {\n      ...ExplanationRecordFields\n    }\n  }\n": types.ConfirmExplanationDocument,
    "\n  mutation CorrectExplanation($id: Long!, $reason: String!) {\n    correctExplanation(id: $id, reason: $reason) {\n      ...ExplanationRecordFields\n    }\n  }\n": types.CorrectExplanationDocument,
    "\n  mutation StartExplanation($input: ExplanationStartInput!) {\n    startExplanation(input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n": types.StartExplanationDocument,
    "\n  fragment ExplanationFormFields on ExplanationFormView {\n    form {\n      id\n      name\n      version\n      isImportant\n      questions\n      registeredBy\n      approvedBy\n      validFrom\n      validTo\n    }\n    texts {\n      id\n      language\n      content\n      origin\n      backTranslation\n      status\n    }\n    state\n    usedCount\n    problems\n  }\n": types.ExplanationFormFieldsFragmentDoc,
    "\n  fragment ExplanationRecordFields on ExplanationRecordView {\n    record {\n      id\n      patientId\n      sessionId\n      hospitalizationId\n      explanationFormId\n      explainedBy\n      listener\n      language\n      interpretation\n      interpreterName\n      interpretationReason\n      shownJapanese\n      shownTranslation\n      addedText\n      patientWords\n      understanding\n      decision\n      decisionReason\n      signatureFileId\n      startedAt\n      endedAt\n      isLateEntry\n      status\n      previousRecordId\n      correctionReason\n    }\n    formName\n    formVersion\n    isImportant\n    questions\n    missing\n  }\n": types.ExplanationRecordFieldsFragmentDoc,
    "\n  query ExplanationForms {\n    explanationForms {\n      ...ExplanationFormFields\n    }\n  }\n": types.ExplanationFormsDocument,
    "\n  query ExplanationRecords($patientId: Long!) {\n    explanationRecords(patientId: $patientId) {\n      ...ExplanationRecordFields\n    }\n  }\n": types.ExplanationRecordsDocument,
    "\n  mutation SaveExplanationForm($id: Long, $input: ExplanationFormInput!) {\n    saveExplanationForm(id: $id, input: $input) {\n      ...ExplanationFormFields\n    }\n  }\n": types.SaveExplanationFormDocument,
    "\n  mutation ApproveExplanationForm($id: Long!) {\n    approveExplanationForm(id: $id) {\n      ...ExplanationFormFields\n    }\n  }\n": types.ApproveExplanationFormDocument,
    "\n  mutation DeleteExplanationForm($id: Long!) {\n    deleteExplanationForm(id: $id)\n  }\n": types.DeleteExplanationFormDocument,
    "\n  query FacilityFiling($id: Long!) {\n    facilityFiling(id: $id) {\n      canSubmit\n      formNumbers\n      standard {\n        id\n        name\n        notation\n      }\n      criteria {\n        from\n        to\n        months\n        shortage\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n  }\n": types.FacilityFilingDocument,
    "\n  mutation RecalculateFacilityFiling($id: Long!) {\n    recalculateFacilityFiling(id: $id) {\n      canSubmit\n    }\n  }\n": types.RecalculateFacilityFilingDocument,
    "\n  query ExportFacilityFiling($id: Long!) {\n    exportFacilityFiling(id: $id)\n  }\n": types.ExportFacilityFilingDocument,
    "\n  mutation SubmitFacilityFiling($id: Long!, $submittedOn: Date) {\n    submitFacilityFiling(id: $id, submittedOn: $submittedOn) {\n      id\n    }\n  }\n": types.SubmitFacilityFilingDocument,
    "\n  query WardStaffing($wardId: Long!, $yearMonth: String!) {\n    wardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n      nightExcessHours\n      nightExcessMonths\n      nightNurses\n      notice\n      nursingRatio\n      patientsFrom\n      patientsTo\n      report {\n        averageNightHours\n        averagePatients\n        nursesPerDay\n        requiredNurses\n        status\n      }\n      people {\n        countedHours\n        excludedHours\n        isNurse\n        nightExclusion\n        nightHours\n        staff {\n          id\n          name\n          occupation\n        }\n        shifts {\n          id\n          startsAt\n          endsAt\n          excludedMinutes\n          nightMinutes\n          isNightOnly\n        }\n      }\n    }\n  }\n": types.WardStaffingDocument,
    "\n  mutation ImportNursingShifts(\n    $wardId: Long!\n    $yearMonth: String!\n    $nightStartsAt: String!\n    $csv: String!\n    $isCheckOnly: Boolean\n  ) {\n    importNursingShifts(\n      wardId: $wardId\n      yearMonth: $yearMonth\n      nightStartsAt: $nightStartsAt\n      csv: $csv\n      isCheckOnly: $isCheckOnly\n    ) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportNursingShiftsDocument,
    "\n  mutation CorrectNursingShift($id: Long!, $excludedMinutes: Int!, $nightMinutes: Int!) {\n    correctNursingShift(id: $id, excludedMinutes: $excludedMinutes, nightMinutes: $nightMinutes) {\n      meetsRatio\n    }\n  }\n": types.CorrectNursingShiftDocument,
    "\n  mutation ConfirmWardStaffing($wardId: Long!, $yearMonth: String!) {\n    confirmWardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n    }\n  }\n": types.ConfirmWardStaffingDocument,
    "\n  query ExportForm9($wardId: Long!, $yearMonth: String!) {\n    exportForm9(wardId: $wardId, yearMonth: $yearMonth)\n  }\n": types.ExportForm9Document,
    "\n  mutation PrepareFacilityFiling($input: FacilityFilingInput!) {\n    prepareFacilityFiling(input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n": types.PrepareFacilityFilingDocument,
    "\n  mutation RegisterAcceptedStandard($input: AcceptedStandardInput!) {\n    registerAcceptedStandard(input: $input) {\n      id\n    }\n  }\n": types.RegisterAcceptedStandardDocument,
    "\n  mutation RegisterFacilityTask($input: FacilityTaskInput!) {\n    registerFacilityTask(input: $input) {\n      id\n    }\n  }\n": types.RegisterFacilityTaskDocument,
    "\n  mutation EnterCriterionResult(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $numerator: Decimal!\n    $denominator: Decimal!\n  ) {\n    enterCriterionResult(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      numerator: $numerator\n      denominator: $denominator\n    ) {\n      id\n    }\n  }\n": types.EnterCriterionResultDocument,
    "\n  mutation DecideFacilityCriterion(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $decision: FacilityCriterionResultDecision!\n  ) {\n    decideFacilityCriterion(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      decision: $decision\n    ) {\n      id\n    }\n  }\n": types.DecideFacilityCriterionDocument,
    "\n  mutation CompleteFacilityTask($id: Long!) {\n    completeFacilityTask(id: $id) {\n      id\n    }\n  }\n": types.CompleteFacilityTaskDocument,
    "\n  mutation AcceptFacilityFiling($id: Long!, $number: String!, $acceptedOn: Date!, $transitionalUntil: Date) {\n    acceptFacilityFiling(\n      id: $id\n      acceptanceNumber: $number\n      acceptedOn: $acceptedOn\n      transitionalUntil: $transitionalUntil\n    ) {\n      validFrom\n    }\n  }\n": types.AcceptFacilityFilingDocument,
    "\n  mutation ReturnFacilityFiling($id: Long!, $reason: String!) {\n    returnFacilityFiling(id: $id, reason: $reason) {\n      id\n    }\n  }\n": types.ReturnFacilityFilingDocument,
    "\n  mutation WithdrawFacilityStandard($id: Long!, $lastDay: Date!) {\n    withdrawFacilityStandard(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.WithdrawFacilityStandardDocument,
    "\n  mutation SaveFacilityFilingCopy($id: Long!, $storageKey: String!) {\n    saveFacilityFilingCopy(id: $id, storageKey: $storageKey) {\n      id\n    }\n  }\n": types.SaveFacilityFilingCopyDocument,
    "\n  mutation RecalculateFacilityCriteria($yearMonth: String!) {\n    recalculateFacilityCriteria(yearMonth: $yearMonth) {\n      mark\n    }\n  }\n": types.RecalculateFacilityCriteriaDocument,
    "\n  fragment CriterionFields on FacilityCriterion {\n    id\n    name\n    notation\n    comparison\n    threshold\n    formula\n    exclusion\n    formNumber\n    periodType\n  }\n": types.CriterionFieldsFragmentDoc,
    "\n  fragment CriterionResultFields on FacilityCriterionResult {\n    value\n    numerator\n    denominator\n    judgement\n    decision\n    yearMonth\n  }\n": types.CriterionResultFieldsFragmentDoc,
    "\n  fragment FacilityTaskFields on FacilityTask {\n    id\n    kind\n    dueOn\n    graceUntil\n    formNumber\n    facilityStandardId\n    completedOn\n  }\n": types.FacilityTaskFieldsFragmentDoc,
    "\n  query FacilityStandards($yearMonth: String!) {\n    facilityStandards {\n      id\n      name\n      notation\n      status\n      wardId\n      acceptanceNumber\n      acceptedOn\n      submittedOn\n      validFrom\n      validTo\n      returnedReason\n      coveredNotations\n      copyStorageKey\n      nursingRatio\n      nursingNeedType\n      transitionalUntil\n      suspendedFrom\n      suspendedTo\n    }\n    facilityCriteriaStatus(yearMonth: $yearMonth) {\n      mark\n      standard {\n        id\n      }\n      criteria {\n        mark\n        isAutomatic\n        isUnconfirmed\n        margin\n        unmetMonths\n        toleratedMonths\n        changeDueOn\n        changeEffectiveFrom\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n    facilityTasks {\n      ...FacilityTaskFields\n    }\n    facilityTaskNotices {\n      daysLeft\n      task {\n        id\n      }\n    }\n  }\n": types.FacilityStandardsDocument,
    "\n  query PatientFileFolders {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n": types.PatientFileFoldersDocument,
    "\n  mutation UpdatePatientFile($id: Long!, $input: PatientFileInput!) {\n    updatePatientFile(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdatePatientFileDocument,
    "\n  mutation DeletePatientFile($id: Long!) {\n    deletePatientFile(id: $id, acceptsWarnings: true)\n  }\n": types.DeletePatientFileDocument,
    "\n  query PatientFiles($patientId: Long!) {\n    patientFiles(patientId: $patientId) {\n      id\n      title\n      memo\n      mimeType\n      storageKey\n      uploadedAt\n      patientFileFolderId\n    }\n  }\n": types.PatientFilesDocument,
    "\n  mutation SavePatientFile($patientId: Long!, $storageKey: String!, $input: PatientFileInput!) {\n    savePatientFile(patientId: $patientId, storageKey: $storageKey, input: $input) {\n      id\n    }\n  }\n": types.SavePatientFileDocument,
    "\n  query ForeignMedicineCandidate($id: Long!) {\n    foreignMedicineCandidate(id: $id) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n": types.ForeignMedicineCandidateDocument,
    "\n  mutation CheckForeignMedicine($id: Long!, $input: ForeignMedicineInput!) {\n    checkForeignMedicine(id: $id, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.CheckForeignMedicineDocument,
    "\n  mutation GiveUpForeignMedicine($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.GiveUpForeignMedicineDocument,
    "\n  fragment ForeignMedicineFields on ForeignMedicineView {\n    medicine {\n      id\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      isTraditional\n      sourceName\n      sourceUrl\n      checkedBy\n      checkedOn\n    }\n    ingredients {\n      id\n      name\n      strength\n      facilityMedicineId\n      facilityMedicineName\n    }\n    needsReview\n  }\n": types.ForeignMedicineFieldsFragmentDoc,
    "\n  fragment PatientForeignMedicineFields on PatientForeignMedicineView {\n    record {\n      id\n      patientId\n      photoFileId\n      readText\n      usageByPatient\n      status\n      patientConfirmedAt\n      checkedBy\n      checkedAt\n      endedOn\n    }\n    medicine {\n      ...ForeignMedicineFields\n    }\n    matches {\n      ingredientName\n      facilityMedicineId\n      facilityMedicineName\n      currentOrders\n      allergyNames\n    }\n  }\n": types.PatientForeignMedicineFieldsFragmentDoc,
    "\n  fragment ForeignMedicineReadingFields on ForeignMedicineReading {\n    result\n    madeBy\n    lines\n    candidate {\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      ingredients {\n        name\n        strength\n      }\n    }\n    known {\n      ...ForeignMedicineFields\n    }\n  }\n": types.ForeignMedicineReadingFieldsFragmentDoc,
    "\n  query PatientForeignMedicines($patientId: Long!) {\n    patientForeignMedicines(patientId: $patientId) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.PatientForeignMedicinesDocument,
    "\n  mutation EndForeignMedicine($id: Long!, $endedOn: Date) {\n    endForeignMedicine(id: $id, endedOn: $endedOn) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.EndForeignMedicineDocument,
    "\n  mutation ConfirmForeignMedicineByPatient($id: Long!, $usageByPatient: String!) {\n    confirmForeignMedicineByPatient(id: $id, usageByPatient: $usageByPatient) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.ConfirmForeignMedicineByPatientDocument,
    "\n  mutation DeletePatientForeignMedicine($id: Long!) {\n    deletePatientForeignMedicine(id: $id)\n  }\n": types.DeletePatientForeignMedicineDocument,
    "\n  mutation ReadForeignMedicine($storageKey: String!) {\n    readForeignMedicine(storageKey: $storageKey) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n": types.ReadForeignMedicineDocument,
    "\n  mutation SavePatientForeignMedicine($patientId: Long!, $input: PatientForeignMedicineInput!) {\n    savePatientForeignMedicine(patientId: $patientId, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.SavePatientForeignMedicineDocument,
    "\n  mutation MarkForeignMedicineUnknown($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n": types.MarkForeignMedicineUnknownDocument,
    "\n  query InstitutionHintRules {\n    institutionHintRules {\n      itemName\n      checkedByName\n      registeredByName\n      origin\n      rule {\n        id\n        reviewAdjustmentId\n        returnReasonId\n        procedureCode\n        medicineCode\n        requirement\n        message\n        responsibleRole\n        status\n        validFrom\n        stoppedOn\n        stopReason\n        registeredAt\n      }\n    }\n  }\n": types.InstitutionHintRulesDocument,
    "\n  query HintRuleDraft($reviewAdjustmentId: Long, $returnReasonId: Long) {\n    institutionHintRuleDraft(reviewAdjustmentId: $reviewAdjustmentId, returnReasonId: $returnReasonId) {\n      procedureCode\n      medicineCode\n      itemName\n      origin\n      requirement\n      message\n      responsibleRole\n      pastCount\n      pastPoints\n      nationalRules {\n        id\n        ruleType\n        source\n      }\n    }\n  }\n": types.HintRuleDraftDocument,
    "\n  query TryHintRule($input: InstitutionHintRuleInput!) {\n    tryInstitutionHintRule(input: $input) {\n      matched\n      total\n      isTooMany\n      includesOriginal\n      examples {\n        serviceDate\n        sessionId\n        hospitalizationId\n        patient {\n          name\n          patientNumber\n        }\n      }\n    }\n  }\n": types.TryHintRuleDocument,
    "\n  mutation SaveHintRule($id: Long, $input: InstitutionHintRuleInput!) {\n    saveInstitutionHintRule(id: $id, input: $input) {\n      origin\n    }\n  }\n": types.SaveHintRuleDocument,
    "\n  mutation ActivateHintRule($id: Long!, $checkedBy: Long!, $validFrom: Date!) {\n    activateInstitutionHintRule(id: $id, checkedBy: $checkedBy, validFrom: $validFrom) {\n      origin\n    }\n  }\n": types.ActivateHintRuleDocument,
    "\n  mutation StopHintRule($id: Long!, $reason: String!) {\n    stopInstitutionHintRule(id: $id, reason: $reason) {\n      origin\n    }\n  }\n": types.StopHintRuleDocument,
    "\n  query HintStatistics($from: Date!, $to: Date!, $departmentId: Long, $isInpatient: Boolean) {\n    calculationHintStatistics(from: $from, to: $to, departmentId: $departmentId, isInpatient: $isInpatient) {\n      procedureCode\n      itemName\n      kind\n      shown\n      resolved\n      notDone\n      notApplicable\n      alreadyWritten\n      proceeded\n      confirmedPoints\n      needsReview\n      setting {\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n      }\n    }\n  }\n": types.HintStatisticsDocument,
    "\n  query HintExcerpts($procedureCode: String!, $kind: CalculationHintKind!, $from: Date!, $to: Date!) {\n    hintExcerpts(procedureCode: $procedureCode, kind: $kind, from: $from, to: $to) {\n      serviceDate\n      text\n    }\n  }\n": types.HintExcerptsDocument,
    "\n  query TryHintSetting($input: HintSettingInput!) {\n    tryHintSetting(input: $input) {\n      shownBefore\n      shownAfter\n    }\n  }\n": types.TryHintSettingDocument,
    "\n  mutation SaveHintSetting($input: HintSettingInput!) {\n    saveHintSetting(input: $input) {\n      id\n    }\n  }\n": types.SaveHintSettingDocument,
    "\n  query HintSettings {\n    hintSettings {\n      itemName\n      changedByName\n      isAbolished\n      setting {\n        id\n        procedureCode\n        kind\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n        validFrom\n      }\n    }\n  }\n": types.HintSettingsDocument,
    "\n  fragment HintFields on CalculationHintView {\n    itemName\n    answeredByName\n    canAnswer\n    patient {\n      id\n      patientNumber\n      name\n    }\n    hint {\n      id\n      sessionId\n      hospitalizationId\n      serviceDate\n      lastServiceDate\n      hintKey\n      kind\n      severity\n      message\n      source\n      responsibleRole\n      status\n      answer\n      answeredAt\n    }\n  }\n": types.HintFieldsFragmentDoc,
    "\n  mutation RefreshHints($sessionId: Long!) {\n    refreshCalculationHints(sessionId: $sessionId) {\n      isEnabled\n      isAvailable\n      hints {\n        ...HintFields\n      }\n    }\n  }\n": types.RefreshHintsDocument,
    "\n  query Hints($sessionId: Long, $hospitalizationId: Long) {\n    calculationHints(sessionId: $sessionId, hospitalizationId: $hospitalizationId) {\n      ...HintFields\n    }\n  }\n": types.HintsDocument,
    "\n  query OpenHints {\n    openCalculationHints {\n      ...HintFields\n    }\n  }\n": types.OpenHintsDocument,
    "\n  mutation AnswerHint($id: Long!, $answer: CalculationHintAnswer!) {\n    answerCalculationHint(id: $id, answer: $answer) {\n      ...HintFields\n    }\n  }\n": types.AnswerHintDocument,
    "\n  mutation ReassignHint($id: Long!, $responsibleRole: ResponsibleRole!) {\n    reassignCalculationHint(id: $id, responsibleRole: $responsibleRole) {\n      ...HintFields\n    }\n  }\n": types.ReassignHintDocument,
    "\n  fragment InquiryFields on CalculationInquiryView {\n    doctorName\n    requestedByName\n    repliedByName\n    sessionId\n    hospitalizationId\n    source\n    overdueDays\n    patient {\n      id\n      patientNumber\n      name\n    }\n    inquiry {\n      id\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      subject\n      questionType\n      question\n      requestedAt\n      doctorId\n      dueOn\n      status\n      answer\n      reply\n      repliedAt\n    }\n  }\n": types.InquiryFieldsFragmentDoc,
    "\n  query Inquiries(\n    $statuses: [CalculationInquiryStatus!]\n    $doctorId: Long\n    $sessionAccountingId: Long\n    $costCalendarId: Long\n  ) {\n    calculationInquiries(\n      statuses: $statuses\n      doctorId: $doctorId\n      sessionAccountingId: $sessionAccountingId\n      costCalendarId: $costCalendarId\n    ) {\n      ...InquiryFields\n    }\n  }\n": types.InquiriesDocument,
    "\n  query InquiryDraft($problemReportId: Long!) {\n    calculationInquiryDraft(problemReportId: $problemReportId) {\n      serviceDate\n      subject\n      source\n      doctorId\n      dueOn\n      latestDueOn\n      sentCount\n      patient {\n        name\n        patientNumber\n      }\n    }\n  }\n": types.InquiryDraftDocument,
    "\n  mutation SendInquiry($input: CalculationInquiryInput!) {\n    sendCalculationInquiry(input: $input) {\n      ...InquiryFields\n    }\n  }\n": types.SendInquiryDocument,
    "\n  mutation ReplyInquiry($id: Long!, $answer: CalculationInquiryAnswer!, $reply: String) {\n    replyCalculationInquiry(id: $id, answer: $answer, reply: $reply) {\n      ...InquiryFields\n    }\n  }\n": types.ReplyInquiryDocument,
    "\n  mutation FinishInquiry($id: Long!) {\n    finishCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n": types.FinishInquiryDocument,
    "\n  mutation CancelInquiry($id: Long!) {\n    cancelCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n": types.CancelInquiryDocument,
    "\n  query RecordRequirements($revisionId: Long!) {\n    recordRequirements(scoreTableRevisionId: $revisionId) {\n      id\n      calculationRuleId\n      role\n      name\n      keywords\n      recordKind\n      responsibleRole\n      source\n    }\n  }\n": types.RecordRequirementsDocument,
    "\n  query RulesForRequirements($revisionId: Long!) {\n    calculationRules(scoreTableRevisionId: $revisionId) {\n      id\n      ruleType\n      medicalProcedureMasterId\n      needsRecord\n      needsDocument\n      source\n    }\n  }\n": types.RulesForRequirementsDocument,
    "\n  mutation SaveRecordRequirement($id: Long, $input: RecordRequirementInput!) {\n    saveRecordRequirement(id: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveRecordRequirementDocument,
    "\n  mutation RemoveRecordRequirement($id: Long!) {\n    removeRecordRequirement(id: $id)\n  }\n": types.RemoveRecordRequirementDocument,
    "\n  query TryRecordKeywords($keywords: String!, $text: String!) {\n    tryRecordKeywords(keywords: $keywords, text: $text) {\n      missing\n      warnings\n      found {\n        keyword\n        start\n        end\n      }\n    }\n  }\n": types.TryRecordKeywordsDocument,
    "\n  mutation ImportInpatientCosts($hospitalizationId: Long!, $from: Date, $to: Date) {\n    importInpatientCosts(hospitalizationId: $hospitalizationId, from: $from, to: $to) {\n      id\n    }\n  }\n": types.ImportInpatientCostsDocument,
    "\n  mutation ChangeCalendarCounts($unitId: Long!, $counts: [DailyCountInput!]!) {\n    changeCalendarCounts(calculationUnitId: $unitId, counts: $counts) {\n      totalPoints\n    }\n  }\n": types.ChangeCalendarCountsDocument,
    "\n  mutation ChangeCalendarRow($change: CalendarUnitChangeInput!) {\n    changeCalendarRow(change: $change) {\n      totalPoints\n    }\n  }\n": types.ChangeCalendarRowDocument,
    "\n  mutation LockCostCalendar($id: Long!) {\n    lockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n": types.LockCostCalendarDocument,
    "\n  mutation UnlockCostCalendar($id: Long!) {\n    unlockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n": types.UnlockCostCalendarDocument,
    "\n  mutation ResolveInpatientCostConflict($id: Long!, $resolution: CostSyncConflictResolution!) {\n    resolveInpatientCostConflict(conflictId: $id, resolution: $resolution) {\n      totalPoints\n    }\n  }\n": types.ResolveInpatientCostConflictDocument,
    "\n  mutation SetHospitalizationInsurance($id: Long!, $combinationId: Long!, $startDate: Date!) {\n    setHospitalizationInsurance(hospitalizationId: $id, insuranceCombinationId: $combinationId, startDate: $startDate) {\n      insuranceName\n    }\n  }\n": types.SetHospitalizationInsuranceDocument,
    "\n  mutation DeleteCostCalendar($id: Long!) {\n    deleteCostCalendar(id: $id)\n  }\n": types.DeleteCostCalendarDocument,
    "\n  query CostCalendarRevisions($calendarId: Long!) {\n    costCalendarRevisions(calendarId: $calendarId) {\n      ...RevisionFields\n    }\n  }\n": types.CostCalendarRevisionsDocument,
    "\n  query CalendarInvoice($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.CalendarInvoiceDocument,
    "\n  query CostCalendars($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n    hospitalization(id: $hospitalizationId) {\n      insuranceName\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      ward {\n        name\n      }\n      room {\n        name\n        bedCount\n      }\n      location {\n        bedPosition\n      }\n    }\n    movementHistory(hospitalizationId: $hospitalizationId) {\n      locations {\n        isCompleted\n        movedAt\n        wardId\n      }\n      departments {\n        isCompleted\n        startDate\n        departmentId\n      }\n    }\n  }\n": types.CostCalendarsDocument,
    "\n  query CostCalendar($id: Long!) {\n    costCalendar(id: $id) {\n      totalPoints\n      dpcPoints\n      patientAmount\n      privateAmount\n      burdenProblems\n      missingDates\n      calendar {\n        id\n        yearMonth\n        isLocked\n        hospitalizationId\n      }\n      patient {\n        id\n        name\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        insuranceAmount\n        mealAmount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      rows {\n        departmentName\n        insuranceName\n        totalPoints\n        unit {\n          id\n          categoryCode\n          claimType\n          insuranceCombinationId\n          departmentId\n          isAutoCalculated\n          accidentSite\n          points\n          feeAmount\n          times\n        }\n        items {\n          ...ItemFields\n        }\n        days {\n          date\n          count\n        }\n      }\n      conflicts {\n        serviceDate\n        orderKind\n        conflict {\n          id\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n": types.CostCalendarDocument,
    "\n  mutation CopyFromPreviousMonth($calendarId: Long!, $unitIds: [Long!]!) {\n    copyFromPreviousMonth(calendarId: $calendarId, calculationUnitIds: $unitIds) {\n      totalPoints\n    }\n  }\n": types.CopyFromPreviousMonthDocument,
    "\n  query CostCalendarDay($calendarId: Long!, $date: Date!) {\n    costCalendarDay(calendarId: $calendarId, date: $date) {\n      totalPoints\n      units {\n        ...UnitFields\n      }\n      bundledItems {\n        calculationItemId\n        name\n        bundledBy\n        containers\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n": types.CostCalendarDayDocument,
    "\n  mutation EditCalendarDay(\n    $calendarId: Long!\n    $date: Date!\n    $changes: [CalendarUnitChangeInput!]\n    $additions: [CalculationUnitInput!]\n  ) {\n    editCalendarDay(calendarId: $calendarId, date: $date, changes: $changes, additions: $additions) {\n      totalPoints\n    }\n  }\n": types.EditCalendarDayDocument,
    "\n  fragment DpcClass on DpcClassification {\n    code\n    diseaseName\n    day1\n    day2\n    day3\n    points1\n    points2\n    points3\n    isFeeForService\n  }\n": types.DpcClassFragmentDoc,
    "\n  query DpcCoding($hospitalizationId: Long!) {\n    dpcCoding(hospitalizationId: $hospitalizationId) {\n      periodStart\n      isSameSeries\n      obstacles\n      doubts\n      feeForServiceReason\n      feeForServiceTreatments\n      bundledTreatments\n      coding {\n        status\n        decidedAt\n      }\n      classification {\n        ...DpcClass\n      }\n      candidates {\n        judgements\n        classification {\n          ...DpcClass\n        }\n      }\n      stage {\n        period\n        dayNumber\n        points\n      }\n      diseases {\n        disease {\n          id\n          displayName\n          dpcRole\n        }\n        master {\n          icd10Code\n        }\n      }\n      monthlyAmounts {\n        id\n        yearMonth\n        days1\n        days2\n        days3\n        points\n        adjustmentPoints\n      }\n    }\n  }\n": types.DpcCodingDocument,
    "\n  mutation DecideDpcCoding($hospitalizationId: Long!, $code: String) {\n    decideDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n": types.DecideDpcCodingDocument,
    "\n  mutation ConfirmDpcCoding($hospitalizationId: Long!, $code: String) {\n    confirmDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n": types.ConfirmDpcCodingDocument,
    "\n  mutation SwitchDpcToFeeForService($hospitalizationId: Long!, $reason: String!) {\n    switchDpcToFeeForService(hospitalizationId: $hospitalizationId, reason: $reason) {\n      periodStart\n    }\n  }\n": types.SwitchDpcToFeeForServiceDocument,
    "\n  query EstimateInpatientCharges($hospitalizationId: Long!, $through: Date!) {\n    estimateInpatientCharges(hospitalizationId: $hospitalizationId, through: $through) {\n      totalAmount\n      months {\n        yearMonth\n        points\n        amount\n        problems\n      }\n    }\n  }\n": types.EstimateInpatientChargesDocument,
    "\n  query InpatientBillings($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      redProblems\n      calendar {\n        id\n        isLocked\n      }\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n        status\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n": types.InpatientBillingsDocument,
    "\n  query FailedCostSyncs($date: Date!) {\n    inpatientCostSyncs(date: $date, status: \"失敗\") {\n      patient {\n        id\n        name\n      }\n    }\n  }\n": types.FailedCostSyncsDocument,
    "\n  mutation StartInvoiceBatch($calendarIds: [Long!]!) {\n    startInpatientInvoiceBatch(costCalendarIds: $calendarIds) {\n      batch {\n        id\n      }\n    }\n  }\n": types.StartInvoiceBatchDocument,
    "\n  mutation CreateInpatientInvoice($calendarId: Long!, $overriddenAmount: Decimal, $overriddenMealAmount: Decimal) {\n    createInpatientInvoice(\n      costCalendarId: $calendarId\n      overriddenAmount: $overriddenAmount\n      overriddenMealAmount: $overriddenMealAmount\n    ) {\n      calendar {\n        id\n      }\n    }\n  }\n": types.CreateInpatientInvoiceDocument,
    "\n  mutation ConfirmInpatientInvoices($ids: [Long!]!) {\n    confirmInpatientInvoices(invoiceIds: $ids) {\n      calendar {\n        id\n      }\n    }\n  }\n": types.ConfirmInpatientInvoicesDocument,
    "\n  mutation CancelInpatientInvoice($id: Long!) {\n    cancelInpatientInvoice(invoiceId: $id) {\n      calendar {\n        id\n      }\n    }\n  }\n": types.CancelInpatientInvoiceDocument,
    "\n  mutation PrintInpatientInvoices($ids: [Long!]!) {\n    printInpatientInvoices(invoiceIds: $ids) {\n      skippedInvoiceIds\n      documents {\n        ...InpatientDocument\n      }\n    }\n  }\n": types.PrintInpatientInvoicesDocument,
    "\n  mutation ImportLabResults($csv: String!, $isCheckOnly: Boolean!) {\n    importLabTestResults(csv: $csv, isCheckOnly: $isCheckOnly) {\n      accepted {\n        line\n        orderId\n        labTestName\n        value\n        abnormalFlag\n      }\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportLabResultsDocument,
    "\n  query LabResults($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          orderId\n          testedOn\n          isWaiting\n          result {\n            value\n            abnormalFlag\n            comment\n          }\n        }\n      }\n    }\n  }\n": types.LabResultsDocument,
    "\n  query LabResultSheet($orderId: Long!, $patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResultSheet(orderId: $orderId) {\n      entries {\n        category\n        enteredByName\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        result {\n          value\n          abnormalFlag\n          comment\n          source\n          enteredAt\n        }\n      }\n    }\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      rows {\n        labTest {\n          id\n        }\n        cells {\n          testedOn\n          result {\n            value\n          }\n        }\n      }\n    }\n  }\n": types.LabResultSheetDocument,
    "\n  mutation EnterLabResults($orderId: Long!, $results: [LabTestResultInput!]!) {\n    enterLabTestResults(orderId: $orderId, results: $results) {\n      order {\n        id\n      }\n    }\n  }\n": types.EnterLabResultsDocument,
    "\n  query LabResultHistory($orderId: Long!, $labTestId: Long!) {\n    labTestResultHistory(orderId: $orderId, labTestId: $labTestId) {\n      enteredByName\n      result {\n        id\n        value\n        enteredAt\n      }\n    }\n  }\n": types.LabResultHistoryDocument,
    "\n  mutation SavePatientLanguage($patientId: Long!, $input: PatientLanguageInput!) {\n    savePatientLanguage(patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n": types.SavePatientLanguageDocument,
    "\n  fragment PatientLanguageFields on PatientLanguage {\n    patientId\n    spokenLanguage\n    needsInterpreter\n    careRequest\n    names {\n      id\n      kind\n      name\n      source\n      confirmedBy\n      confirmedAt\n    }\n    suggestedName\n    unagreedExplanations\n  }\n": types.PatientLanguageFieldsFragmentDoc,
    "\n  query PatientLanguage($patientId: Long!) {\n    patientLanguage(patientId: $patientId) {\n      ...PatientLanguageFields\n    }\n  }\n": types.PatientLanguageDocument,
    "\n  query PatientLanguages($patientIds: [Long!]!) {\n    patientLanguages(patientIds: $patientIds) {\n      ...PatientLanguageFields\n    }\n  }\n": types.PatientLanguagesDocument,
    "\n  mutation SavePatientName($id: Long, $patientId: Long!, $input: PatientNameInput!) {\n    savePatientName(id: $id, patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n": types.SavePatientNameDocument,
    "\n  mutation DeletePatientName($id: Long!) {\n    deletePatientName(id: $id) {\n      ...PatientLanguageFields\n    }\n  }\n": types.DeletePatientNameDocument,
    "\n  query SimilarPatients($name: String!, $birthDate: Date) {\n    similarPatients(name: $name, birthDate: $birthDate) {\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          birthDate\n          address\n        }\n      }\n      matchedKind\n      matchedName\n      isSameBirthDate\n    }\n  }\n": types.SimilarPatientsDocument,
    "\n  mutation AcceptInvitation($email: String!, $invitationCode: String!, $password: String!) {\n    acceptInvitation(email: $email, invitationCode: $invitationCode, password: $password)\n  }\n": types.AcceptInvitationDocument,
    "\n  mutation ActivateAccount($email: String!, $otp: String!) {\n    activateAccount(email: $email, otp: $otp)\n  }\n": types.ActivateAccountDocument,
    "\n  mutation RequestPasswordReset($email: String!) {\n    requestPasswordReset(email: $email)\n  }\n": types.RequestPasswordResetDocument,
    "\n  mutation ResetPassword($email: String!, $code: String!, $password: String!) {\n    resetPassword(email: $email, code: $code, password: $password)\n  }\n": types.ResetPasswordDocument,
    "\n  query MeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n      }\n    }\n  }\n": types.MeasurementCategoriesDocument,
    "\n  mutation SaveMeasurement($patientId: Long!, $input: MeasurementInput!) {\n    saveMeasurement(patientId: $patientId, input: $input) {\n      recordedBy\n    }\n  }\n": types.SaveMeasurementDocument,
    "\n  mutation UpdateMeasurement($id: Long!, $values: [MeasurementValueInput!]!, $recordedAt: DateTime) {\n    updateMeasurement(id: $id, values: $values, recordedAt: $recordedAt) {\n      recordedBy\n    }\n  }\n": types.UpdateMeasurementDocument,
    "\n  mutation DeleteMeasurement($id: Long!) {\n    deleteMeasurement(id: $id) {\n      recordedBy\n    }\n  }\n": types.DeleteMeasurementDocument,
    "\n  query MeasurementRevisions($id: Long!) {\n    measurementRevisions(measurementRecordId: $id) {\n      editedBy\n      revision {\n        id\n        editedAt\n        content\n      }\n    }\n  }\n": types.MeasurementRevisionsDocument,
    "\n  query MeasurementSheet($patientId: Long!, $categoryId: Long!) {\n    measurementSheet(patientId: $patientId, measurementCategoryId: $categoryId) {\n      items {\n        isVisible\n        item {\n          id\n          name\n          section\n          unit\n          description\n          inputType\n          decimalPlaces\n          isRequired\n          acceptsOutOfRange\n          aggregateMethod\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        options {\n          label\n          score\n        }\n      }\n    }\n  }\n": types.MeasurementSheetDocument,
    "\n  query Measurements($patientId: Long!, $categoryId: Long!, $from: Date!, $to: Date!) {\n    measurements(patientId: $patientId, measurementCategoryId: $categoryId, from: $from, to: $to) {\n      recordedBy\n      updatedBy\n      record {\n        id\n        recordedAt\n        updatedAt\n      }\n      values {\n        measurementItemId\n        value\n        memo\n        abnormalFlag\n      }\n    }\n  }\n": types.MeasurementsDocument,
    "\n  query StayForMedicalCategory($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        wardType\n      }\n    }\n  }\n": types.StayForMedicalCategoryDocument,
    "\n  query MedicalCategories($hospitalizationId: Long!) {\n    medicalCategories(hospitalizationId: $hospitalizationId) {\n      id\n      medicalCategory\n      targetCategory\n      startDate\n      endDate\n    }\n  }\n": types.MedicalCategoriesDocument,
    "\n  mutation RegisterMedicalCategory($hospitalizationId: Long!, $input: MedicalCategoryInput!) {\n    registerMedicalCategory(hospitalizationId: $hospitalizationId, input: $input) {\n      id\n    }\n  }\n": types.RegisterMedicalCategoryDocument,
    "\n  mutation UpdateMedicalCategory($id: Long!, $input: MedicalCategoryInput!) {\n    updateMedicalCategory(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateMedicalCategoryDocument,
    "\n  mutation SetItemVisibility($patientId: Long!, $itemId: Long!, $isVisible: Boolean!) {\n    setMeasurementItemVisibility(patientId: $patientId, measurementItemId: $itemId, isVisible: $isVisible) {\n      isVisible\n    }\n  }\n": types.SetItemVisibilityDocument,
    "\n  query AllergiesForOrder($patientId: Long!, $kind: OrderKind!) {\n    allergiesForOrder(patientId: $patientId, kind: $kind) {\n      category\n      isNone\n      isUnconfirmed\n      active {\n        name\n      }\n    }\n  }\n": types.AllergiesForOrderDocument,
    "\n  fragment PrescriptionSheet on PrescriptionSheet {\n    title\n    exchangeNumber\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientName\n    patientBirthDate\n    patientAddress\n    doctorName\n    narcoticLicenseNumber\n    issuedOn\n    validUntil\n    refillCount\n    insurerNumber\n    insuranceSymbol\n    insuranceNumber\n    relationship\n    subsidies {\n      payerNumber\n      recipientNumber\n    }\n    lines\n    remarks\n  }\n": types.PrescriptionSheetFragmentDoc,
    "\n  query PrescriptionIssues($orderId: Long!) {\n    prescriptionIssues(orderId: $orderId) {\n      id\n      issueType\n      registeredAt\n      status\n      exchangeNumber\n    }\n  }\n": types.PrescriptionIssuesDocument,
    "\n  query PrescriptionSheet($orderId: Long!) {\n    prescriptionSheet(orderId: $orderId) {\n      ...PrescriptionSheet\n    }\n  }\n": types.PrescriptionSheetDocument,
    "\n  mutation IssuePrescription($orderId: Long!, $issueType: ElectronicPrescriptionIssueType!) {\n    issuePrescription(orderId: $orderId, issueType: $issueType) {\n      notice\n      sheet {\n        ...PrescriptionSheet\n      }\n    }\n  }\n": types.IssuePrescriptionDocument,
    "\n  mutation AuthenticateWithHpki($pin: String!) {\n    authenticateWithHpki(pin: $pin)\n  }\n": types.AuthenticateWithHpkiDocument,
    "\n  mutation CancelPrescriptionIssue($id: Long!) {\n    cancelPrescriptionIssue(id: $id) {\n      id\n    }\n  }\n": types.CancelPrescriptionIssueDocument,
    "\n  query SearchMedicines($keyword: String!, $on: Date) {\n    searchMedicines(keyword: $keyword, on: $on) {\n      facilityMedicine {\n        id\n        name\n        unit\n        dosageForms\n        bloodKind\n      }\n      medicine {\n        isNarcotic\n        isSelfInjectable\n        maxDays\n      }\n    }\n  }\n": types.SearchMedicinesDocument,
    "\n  query SearchPhysiologicalTests($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchPhysiologicalTests(keyword: $keyword, on: $on, setting: $setting) {\n      code\n      name\n      sectionCode\n      points\n      pointType\n      itemKind\n    }\n  }\n": types.SearchPhysiologicalTestsDocument,
    "\n  query SearchAccountingItems($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchAccountingItems(keyword: $keyword, on: $on, setting: $setting) {\n      totalProcedures\n      procedures {\n        code\n        name\n        sectionCode\n        points\n        pointType\n        itemKind\n      }\n      medicines {\n        facilityMedicine {\n          id\n          name\n          unit\n        }\n        medicine {\n          code\n        }\n      }\n      equipment {\n        code\n        name\n        unit\n      }\n      nonInsuredServices {\n        id\n        name\n      }\n    }\n  }\n": types.SearchAccountingItemsDocument,
    "\n  query SearchNationalMedicines($keyword: String!, $on: Date) {\n    searchNationalMedicines(keyword: $keyword, on: $on) {\n      code\n      name\n      unit\n      price\n      dosageForm\n    }\n  }\n": types.SearchNationalMedicinesDocument,
    "\n  query SearchComments($keyword: String!) {\n    searchComments(keyword: $keyword) {\n      code\n      text\n      needsValue\n    }\n  }\n": types.SearchCommentsDocument,
    "\n    mutation OrderPrescription($header: OrderHeaderInput!, $input: PrescriptionInput!) {\n      orderPrescription(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderPrescriptionDocument,
    "\n    mutation OrderInjection($header: OrderHeaderInput!, $input: InjectionInput!) {\n      orderInjection(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderInjectionDocument,
    "\n    mutation OrderLabTests($header: OrderHeaderInput!, $input: LabTestOrderInput!) {\n      orderLabTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderLabTestsDocument,
    "\n    mutation OrderPhysiologicalTests($header: OrderHeaderInput!, $input: PhysiologicalOrderInput!) {\n      orderPhysiologicalTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderPhysiologicalTestsDocument,
    "\n    mutation OrderImaging($header: OrderHeaderInput!, $input: ImagingOrderInput!) {\n      orderImaging(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderImagingDocument,
    "\n    mutation OrderRehabilitation($header: OrderHeaderInput!, $input: RehabilitationInput!) {\n      orderRehabilitation(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderRehabilitationDocument,
    "\n    mutation OrderMeal($header: OrderHeaderInput!, $input: MealOrderInput!) {\n      orderMeal(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderMealDocument,
    "\n    mutation RequestAccounting($header: OrderHeaderInput!, $input: AccountingRequestInput!) {\n      requestAccounting(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.RequestAccountingDocument,
    "\n    mutation OrderTransfusion($header: OrderHeaderInput!, $input: TransfusionInput!) {\n      orderTransfusion(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  ": types.OrderTransfusionDocument,
    "\n    mutation ChangePrescription($id: Long!, $change: OrderChangeInput!, $input: PrescriptionInput!) {\n      changePrescription(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangePrescriptionDocument,
    "\n    mutation ChangeInjection($id: Long!, $change: OrderChangeInput!, $input: InjectionInput!) {\n      changeInjection(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeInjectionDocument,
    "\n    mutation ChangeLabTests($id: Long!, $change: OrderChangeInput!, $input: LabTestOrderInput!) {\n      changeLabTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeLabTestsDocument,
    "\n    mutation ChangePhysiologicalTests($id: Long!, $change: OrderChangeInput!, $input: PhysiologicalOrderInput!) {\n      changePhysiologicalTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangePhysiologicalTestsDocument,
    "\n    mutation ChangeImaging($id: Long!, $change: OrderChangeInput!, $input: ImagingOrderInput!) {\n      changeImaging(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeImagingDocument,
    "\n    mutation ChangeMeal($id: Long!, $change: OrderChangeInput!, $input: MealOrderInput!) {\n      changeMeal(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeMealDocument,
    "\n    mutation ChangeAccountingRequest($id: Long!, $change: OrderChangeInput!, $input: AccountingRequestInput!) {\n      changeAccountingRequest(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeAccountingRequestDocument,
    "\n    mutation ChangeTransfusion($id: Long!, $change: OrderChangeInput!, $input: TransfusionInput!) {\n      changeTransfusion(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  ": types.ChangeTransfusionDocument,
    "\n  mutation UpdateRehabilitation($orderId: Long!, $startDate: Date!, $note: String, $input: RehabilitationInput!) {\n    updateRehabilitation(orderId: $orderId, startDate: $startDate, note: $note, input: $input) {\n      doctorName\n    }\n  }\n": types.UpdateRehabilitationDocument,
    "\n  mutation ConfirmOrderCancellation($id: Long!) {\n    confirmOrderCancellation(id: $id) {\n      doctorName\n    }\n  }\n": types.ConfirmOrderCancellationDocument,
    "\n  mutation JudgeOtcSimilar($orderRpItemId: Long!, $input: OtcJudgementInput!) {\n    judgeOtcSimilar(orderRpItemId: $orderRpItemId, input: $input) {\n      doctorName\n    }\n  }\n": types.JudgeOtcSimilarDocument,
    "\n  query StandardRehabilitationLimit(\n    $diseaseCategory: RehabilitationOrderDetailDiseaseCategory!\n    $startDateForLimit: Date!\n  ) {\n    standardRehabilitationLimit(diseaseCategory: $diseaseCategory, startDateForLimit: $startDateForLimit)\n  }\n": types.StandardRehabilitationLimitDocument,
    "\n  query OrderMasters($on: Date!, $patientId: Long!, $hasPatient: Boolean!, $needsBlood: Boolean!) {\n    labTests(on: $on, onlyOrderable: true) {\n      id\n      name\n      resultCategory\n    }\n    imagingDevices(on: $on) {\n      id\n      name\n      method\n    }\n    imagingOptions(on: $on) {\n      id\n      kind\n      name\n      method\n      hasLaterality\n    }\n    mealItems(on: $on) {\n      id\n      category\n      name\n    }\n    patientDiseases(patientId: $patientId) @include(if: $hasPatient) {\n      disease {\n        id\n        displayName\n        endDate\n      }\n    }\n    transfusionReadiness(patientId: $patientId) @include(if: $hasPatient) {\n      consentFiles {\n        id\n        title\n      }\n    }\n    facilityMedicines(on: $on) @include(if: $needsBlood) {\n      facilityMedicine {\n        id\n        name\n        bloodKind\n      }\n    }\n  }\n": types.OrderMastersDocument,
    "\n  mutation CancelOrder($id: Long!, $reason: String!) {\n    cancelOrder(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n": types.CancelOrderDocument,
    "\n  mutation DiscontinueOrder($id: Long!, $from: Date!, $rpNumber: Int, $reason: String) {\n    discontinueOrder(id: $id, from: $from, rpNumber: $rpNumber, reason: $reason) {\n      doctorName\n    }\n  }\n": types.DiscontinueOrderDocument,
    "\n  mutation DecideOrderDate($id: Long!, $date: Date!) {\n    decideOrderDate(id: $id, date: $date) {\n      doctorName\n    }\n  }\n": types.DecideOrderDateDocument,
    "\n  query OrderHistory($orderId: Long!) {\n    orderHistory(orderId: $orderId) {\n      changedAt\n      changedBy\n      status\n      reason\n      changes\n    }\n  }\n": types.OrderHistoryDocument,
    "\n  fragment RpFields on RpView {\n    usageName\n    rp {\n      id\n      rpNumber\n      dosageForm\n      prescriptionType\n      dispensing\n      dosageUsageId\n      usageNote\n      isAsNeeded\n      days\n      repeatCount\n      intervalDays\n      isExcludedFromPolypharmacy\n      dispensingInstruction\n      bodySite\n      excessReason\n      injectionTechnique\n      infusionRate\n      isSlidingScale\n      discontinuedFrom\n    }\n    timings {\n      scheduledTime\n      timing\n    }\n    items {\n      code\n      name\n      isNarcotic\n      item {\n        id\n        facilityMedicineId\n        equipmentMasterId\n        dose\n        unit\n        billingQuantity\n        isBroughtIn\n        isWardStock\n        genericSubstitution\n        noSubstitutionReason\n        selectedTreatmentReason\n        comment\n        isCommentPrinted\n      }\n      otcSimilarJudgement {\n        result\n        exemptReason\n        evidence\n        useStartedOn\n      }\n    }\n  }\n": types.RpFieldsFragmentDoc,
    "\n  fragment OrderContentFields on OrderContent {\n    __typename\n    ... on Prescription {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on Injection {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on LabTestContent {\n      tests: items {\n        item {\n          isUrgent\n        }\n        labTest {\n          id\n          name\n        }\n      }\n    }\n    ... on PhysiologicalContent {\n      procedures: items {\n        item {\n          comment\n        }\n        procedure {\n          code\n          name\n        }\n      }\n    }\n    ... on ImagingContent {\n      imaging: detail {\n        imagingDeviceId\n        modality\n        bodyPartOptionId\n        bodyPart\n        laterality\n        directions\n        imageCount\n        condition\n        contrastMethod\n        contrastMedicineId\n        contrastQuantity\n        supplement\n      }\n      contrastMedicine {\n        id\n        name\n        unit\n      }\n    }\n    ... on RehabilitationContent {\n      rehabilitation: detail {\n        diseaseCategory\n        patientDiseaseId\n        startReason\n        startDateForLimit\n        hasPt\n        hasOt\n        hasSt\n        ptContent\n        otContent\n        stContent\n        complication\n        contraindication\n        goal\n        location\n        planEvaluatedOn\n        additionTarget\n        additionStartReason\n        additionStartDate\n        earlyAdditionAdmissionDate\n        previousAdmissionDate\n        isTransferredIn\n      }\n      disease {\n        displayName\n      }\n      acutePeriods {\n        state\n        isSuspected\n        startedOn\n        endedOn\n      }\n      additionPeriods {\n        addition\n        to\n      }\n    }\n    ... on MealContent {\n      meal: detail {\n        startTiming\n        endTiming\n        dietItemId\n        specialDietKind\n        specialDietDisease\n        isOnlyTubeProduct\n        stapleItemId\n        sideItemId\n        tubeItemId\n        drinkItemId\n        caution\n      }\n      diet {\n        name\n      }\n      staple {\n        name\n      }\n      side {\n        name\n      }\n      tube {\n        name\n      }\n      drink {\n        name\n      }\n    }\n    ... on AccountingRequestContent {\n      undecided {\n        sectionCode\n        name\n        choiceValues\n        quantity\n        note\n      }\n      requests: items {\n        code\n        name\n        item {\n          medicalProcedureMasterId\n          facilityMedicineId\n          equipmentMasterId\n          nonInsuredServiceId\n          quantity\n          minutes\n          note\n        }\n      }\n    }\n    ... on TransfusionContent {\n      transfusion: detail {\n        facilityMedicineId\n        product\n        units\n        scheduledTime\n        bloodTypeConfirmed\n        consentFileId\n        emergencyReason\n      }\n      bags\n      medicine {\n        unit\n      }\n    }\n  }\n": types.OrderContentFieldsFragmentDoc,
    "\n  fragment OrderFields on OrderView {\n    createdByName\n    doctorName\n    order {\n      id\n      kind\n      scope\n      status\n      sessionId\n      hospitalizationId\n      patientId\n      doctorId\n      createdBy\n      startDate\n      endDate\n      note\n      refillCount\n      insuranceCombinationId\n    }\n    content {\n      ...OrderContentFields\n    }\n  }\n": types.OrderFieldsFragmentDoc,
    "\n  query OtcSimilarCheck($patientId: Long!, $medicineIds: [Long!]!, $isInpatient: Boolean!, $on: Date!) {\n    otcSimilarCheck(patientId: $patientId, facilityMedicineIds: $medicineIds, isInpatient: $isInpatient, on: $on) {\n      automaticReason\n      pregnancyNotice\n      pregnancyAnswer {\n        answeredOn\n        pregnancy\n        isLactating\n        method\n      }\n      medicines {\n        facilityMedicineId\n        suggestedResult\n        usedSince\n        longTermFrom\n        master {\n          isExemptForPregnancy\n          isExemptForLactation\n          longTermCondition\n        }\n        exemptIndications {\n          indication\n        }\n        previous {\n          prescribedOn\n          judgement {\n            result\n            exemptReason\n          }\n        }\n      }\n    }\n  }\n": types.OtcSimilarCheckDocument,
    "\n  query PatientOrders($patientId: Long!, $kind: OrderKind, $after: Long) {\n    patientOrders(patientId: $patientId, kind: $kind, includesCancelled: true, after: $after) {\n      hasMoreEnded\n      activeOrders {\n        ...OrderFields\n      }\n      endedOrders {\n        ...OrderFields\n      }\n    }\n  }\n": types.PatientOrdersDocument,
    "\n  mutation RecordPregnancyAnswer($patientId: Long!, $input: PregnancyAnswerInput!) {\n    recordPregnancyAnswer(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RecordPregnancyAnswerDocument,
    "\n  query PrescriptionSettings($on: Date!) {\n    dosageUsages(on: $on) {\n      id\n      name\n      isAsNeeded\n    }\n    hospitalSettings {\n      medicalInstitution {\n        isRefillEnabled\n      }\n    }\n  }\n": types.PrescriptionSettingsDocument,
    "\n  query PrescriptionDefaults($hospitalizationId: Long!) {\n    prescriptionDefaults(hospitalizationId: $hospitalizationId) {\n      prescriptionType\n      startDate\n      days\n    }\n  }\n": types.PrescriptionDefaultsDocument,
    "\n  query ProcedureChoices($sectionCode: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    procedureChoices(sectionCode: $sectionCode, on: $on, setting: $setting) {\n      values {\n        name\n        options\n      }\n      procedures {\n        code\n        name\n        points\n        itemKind\n        choiceCondition\n      }\n    }\n  }\n": types.ProcedureChoicesDocument,
    "\n  query SessionOrders($sessionId: Long!) {\n    orders(sessionId: $sessionId) {\n      ...OrderFields\n    }\n  }\n": types.SessionOrdersDocument,
    "\n  query OrderSetChoices($patientId: Long!, $on: Date!) {\n    orderSets(patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        kind\n        name\n        orderSetFolderId\n      }\n      items {\n        itemKind\n      }\n    }\n    orderSetFolders {\n      id\n      name\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n": types.OrderSetChoicesDocument,
    "\n  query ExpandedSet($id: Long!, $patientId: Long!, $startDate: Date!) {\n    expandOrderSet(orderSetId: $id, patientId: $patientId, startDate: $startDate) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n": types.ExpandedSetDocument,
    "\n  mutation ApplyOrderSet($id: Long!, $header: OrderHeaderInput!, $items: [OrderSetItemInput!]!, $documentTypeId: Long) {\n    applyOrderSet(orderSetId: $id, header: $header, items: $items, clinicalDocumentTypeId: $documentTypeId) {\n      orders {\n        doctorName\n      }\n    }\n  }\n": types.ApplyOrderSetDocument,
    "\n  fragment PatientAlerts on PatientAlerts {\n    allergyNames\n    hasInfection\n  }\n": types.PatientAlertsFragmentDoc,
    "\n  query PatientInfections($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      infections {\n        id\n        name\n        isSuspected\n        startedOn\n        endedOn\n      }\n    }\n  }\n": types.PatientInfectionsDocument,
    "\n  mutation ChangeBurdenRate($id: Long!, $burdenRate: Int!, $effectiveFrom: Date!) {\n    changeBurdenRate(id: $id, burdenRate: $burdenRate, effectiveFrom: $effectiveFrom) {\n      warnings\n    }\n  }\n": types.ChangeBurdenRateDocument,
    "\n  mutation RecordOtherPayment($patientSubsidyId: Long!, $amount: Decimal!, $paidOn: Date!) {\n    recordOtherInstitutionPayment(patientSubsidyId: $patientSubsidyId, amount: $amount, paidOn: $paidOn) {\n      id\n    }\n  }\n": types.RecordOtherPaymentDocument,
    "\n  mutation RemoveOtherPayment($id: Long!) {\n    removeOtherInstitutionPayment(id: $id)\n  }\n": types.RemoveOtherPaymentDocument,
    "\n  mutation RegisterAllergy($patientId: Long!, $input: AllergyInput!) {\n    registerPatientAllergy(patientId: $patientId, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n": types.RegisterAllergyDocument,
    "\n  mutation UpdateAllergy($id: Long!, $input: AllergyInput!) {\n    updatePatientAllergy(id: $id, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n": types.UpdateAllergyDocument,
    "\n  mutation DeleteAllergy($id: Long!) {\n    deletePatientAllergy(id: $id) {\n      allergies {\n        id\n      }\n    }\n  }\n": types.DeleteAllergyDocument,
    "\n  mutation RegisterInfection($patientId: Long!, $input: InfectionInput!) {\n    registerPatientInfection(patientId: $patientId, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n": types.RegisterInfectionDocument,
    "\n  mutation UpdateInfection($id: Long!, $input: InfectionInput!) {\n    updatePatientInfection(id: $id, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n": types.UpdateInfectionDocument,
    "\n  mutation DeleteInfection($id: Long!) {\n    deletePatientInfection(id: $id) {\n      infections {\n        id\n      }\n    }\n  }\n": types.DeleteInfectionDocument,
    "\n  query PatientPrecautions($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      allergies {\n        id\n        category\n        name\n        medicineCode\n        startedOn\n        endedOn\n      }\n      infections {\n        id\n        name\n        isSuspected\n        isDisclosed\n        startedOn\n        endedOn\n      }\n      statuses {\n        category\n        isNone\n        isUnconfirmed\n        lastRecordedBy\n        lastRecord {\n          id\n          kind\n          recordedAt\n          recordedBy\n        }\n        active {\n          name\n        }\n      }\n    }\n  }\n": types.PatientPrecautionsDocument,
    "\n  mutation ConfirmAllergies($patientId: Long!, $category: PatientAllergyCategory!) {\n    confirmAllergies(patientId: $patientId, category: $category) {\n      statuses {\n        category\n      }\n    }\n  }\n": types.ConfirmAllergiesDocument,
    "\n  mutation CancelAllergyConfirmation($id: Long!) {\n    cancelAllergyConfirmation(id: $id) {\n      statuses {\n        category\n      }\n    }\n  }\n": types.CancelAllergyConfirmationDocument,
    "\n  mutation RegisterHealthInsurance($patientId: Long!, $input: HealthInsuranceInput!) {\n    registerHealthInsurance(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n": types.RegisterHealthInsuranceDocument,
    "\n  mutation UpdateHealthInsurance($id: Long!, $input: HealthInsuranceInput!) {\n    updateHealthInsurance(id: $id, input: $input) {\n      warnings\n    }\n  }\n": types.UpdateHealthInsuranceDocument,
    "\n  mutation RegisterAccidentInsurance($patientId: Long!, $input: AccidentInsuranceInput!) {\n    registerAccidentInsurance(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RegisterAccidentInsuranceDocument,
    "\n  mutation UpdateAccidentInsurance($id: Long!, $input: AccidentInsuranceInput!) {\n    updateAccidentInsurance(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateAccidentInsuranceDocument,
    "\n  mutation RemoveAccidentInsurance($id: Long!) {\n    removeAccidentInsurance(id: $id)\n  }\n": types.RemoveAccidentInsuranceDocument,
    "\n  mutation RegisterPatientSubsidy($patientId: Long!, $input: PatientSubsidyInput!) {\n    registerPatientSubsidy(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n": types.RegisterPatientSubsidyDocument,
    "\n  mutation UpdatePatientSubsidy($id: Long!, $input: PatientSubsidyInput!) {\n    updatePatientSubsidy(id: $id, input: $input) {\n      warnings\n    }\n  }\n": types.UpdatePatientSubsidyDocument,
    "\n  mutation SaveCeilingAmount($patientId: Long!, $id: Long, $input: CeilingAmountInput!) {\n    saveCeilingAmount(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveCeilingAmountDocument,
    "\n  mutation SaveBurdenExemption($patientId: Long!, $id: Long, $input: BurdenExemptionInput!) {\n    saveBurdenExemption(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveBurdenExemptionDocument,
    "\n  mutation SaveCareInsurance($patientId: Long!, $id: Long, $input: CareInsuranceInput!) {\n    saveCareInsurance(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n": types.SaveCareInsuranceDocument,
    "\n  query DefaultBurdenRate(\n    $patientId: Long!\n    $insuranceSystem: PatientHealthInsuranceInsuranceSystem!\n    $validFrom: Date!\n  ) {\n    defaultBurdenRate(patientId: $patientId, insuranceSystem: $insuranceSystem, validFrom: $validFrom)\n  }\n": types.DefaultBurdenRateDocument,
    "\n  query PublicSubsidyChoices($on: Date!) {\n    publicSubsidies(on: $on) {\n      subsidy {\n        id\n        lawNumber\n        name\n      }\n    }\n  }\n": types.PublicSubsidyChoicesDocument,
    "\n  query LaborOffices($name: String!) {\n    laborOffices(name: $name) {\n      code\n      bureauCode\n      name\n    }\n  }\n": types.LaborOfficesDocument,
    "\n  query PatientCoverage($patientId: Long!) {\n    patientInsurances(patientId: $patientId) {\n      notices\n      healthInsurances {\n        isClaimable\n        warnings\n        insurance {\n          id\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          burdenRate\n          validFrom\n          validTo\n        }\n      }\n      accidentInsurances {\n        id\n        kind\n        accidentType\n        laborInsuranceNumber\n        injuredOn\n        businessName\n        businessAddress\n        laborOffice\n        memo\n      }\n    }\n    patientSubsidies(patientId: $patientId) {\n      warnings\n      subsidy {\n        name\n        lawNumber\n        isCeilingManaged\n      }\n      patientSubsidy {\n        id\n        publicSubsidyId\n        payerNumber\n        recipientNumber\n        incomeCategory\n        ceilingAmount\n        validFrom\n        validTo\n      }\n      otherInstitutionPayments {\n        id\n        amount\n        paidOn\n      }\n    }\n    patientLimits(patientId: $patientId) {\n      isBurdenZero\n      ceilingAmounts {\n        id\n        incomeCategory\n        isMultipleApplicable\n        isLongTerm\n        highCostCount\n        validFrom\n        validTo\n      }\n      burdenExemptions {\n        id\n        kind\n        validFrom\n        validTo\n      }\n      careInsurances {\n        id\n        careLevel\n        certificationStatus\n        validFrom\n        validTo\n      }\n    }\n    insuranceCombinations(patientId: $patientId) {\n      id\n      name\n    }\n  }\n": types.PatientCoverageDocument,
    "\n  query Encounters($patientId: Long!, $today: Date!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      doctor {\n        id\n      }\n      ward {\n        name\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n        doctorId\n      }\n    }\n    patientSessions(patientId: $patientId, limit: 1) {\n      sessions {\n        session {\n          id\n        }\n      }\n    }\n  }\n": types.EncountersDocument,
    "\n  fragment PatientBasics on Patient {\n    id\n    patientNumber\n    name\n    kana\n    formerName\n    birthDate\n    sex\n    postalCode\n    address\n    phoneNumber\n    note\n    isTest\n    diedAt\n  }\n": types.PatientBasicsFragmentDoc,
    "\n  mutation RegisterPatient($input: PatientInput!) {\n    registerPatient(input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n": types.RegisterPatientDocument,
    "\n  mutation UpdatePatient($id: Long!, $input: PatientInput!) {\n    updatePatient(id: $id, input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n": types.UpdatePatientDocument,
    "\n  query NextPatientNumber {\n    nextPatientNumber\n  }\n": types.NextPatientNumberDocument,
    "\n  query PatientChoices($search: String!) {\n    patients(search: $search, limit: 8) {\n      age\n      hasSameName\n      patient {\n        id\n        patientNumber\n        name\n        kana\n        sex\n        birthDate\n        address\n      }\n    }\n  }\n": types.PatientChoicesDocument,
    "\n  query PatientCandidates($search: String!) {\n    patientCandidates(search: $search) {\n      total\n      rows {\n        lastVisitedOn\n        todayVisitPurposes\n        isInHospital\n        patient {\n          age\n          patient {\n            id\n            patientNumber\n            name\n            kana\n            sex\n          }\n        }\n      }\n    }\n  }\n": types.PatientCandidatesDocument,
    "\n  query PatientList($category: PatientListCategory!, $search: String!, $doctorId: Long, $wardId: Long, $limit: Int!) {\n    patientList(category: $category, search: $search, doctorId: $doctorId, wardId: $wardId, limit: $limit) {\n      lastVisitedOn\n      patient {\n        age\n        hasSameName\n        alerts {\n          ...PatientAlerts\n        }\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n          note\n        }\n      }\n      hospitalization {\n        dayNumber\n        hospitalization {\n          status\n          admittedOn\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n        location {\n          bedPosition\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": types.PatientListDocument,
    "\n  query PatientCounts($search: String!, $doctorId: Long, $wardId: Long) {\n    patientListCounts(search: $search, doctorId: $doctorId, wardId: $wardId) {\n      category\n      count\n    }\n  }\n": types.PatientCountsDocument,
    "\n  query PriorStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        feeStartDate\n        priorDays\n      }\n    }\n    priorHospitalizations(patientId: $patientId) {\n      id\n      institutionName\n      institutionCode\n      admittedOn\n      dischargedOn\n      diseaseName\n      feeKind\n      source\n      isSpecialRelation\n      selectiveDays\n    }\n  }\n": types.PriorStaysDocument,
    "\n  query StartDateProposal($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    proposeStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      basis\n      feeStartDate\n      priorDays\n      reason\n    }\n  }\n": types.StartDateProposalDocument,
    "\n  mutation RegisterPriorStay($patientId: Long!, $input: PriorHospitalizationInput!) {\n    registerPriorHospitalization(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.RegisterPriorStayDocument,
    "\n  mutation UpdatePriorStay($id: Long!, $input: PriorHospitalizationInput!) {\n    updatePriorHospitalization(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdatePriorStayDocument,
    "\n  mutation RemovePriorStay($id: Long!) {\n    removePriorHospitalization(id: $id)\n  }\n": types.RemovePriorStayDocument,
    "\n  mutation ConfirmStartDate($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    confirmStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": types.ConfirmStartDateDocument,
    "\n  query InsuranceConfirmations($patientId: Long!) {\n    insuranceConfirmations(patientId: $patientId) {\n      id\n      targetKind\n      method\n      confirmedAt\n      confirmedBy\n    }\n  }\n": types.InsuranceConfirmationsDocument,
    "\n  query PatientVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientSessions(patientId: $patientId, after: $after) {\n      hasMore\n      sessions {\n        hasRecord\n        session {\n          id\n          scheduledAt\n          status\n        }\n        visitPurpose {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": types.PatientVisitsDocument,
    "\n  query MissingQualification($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        address\n        phoneNumber\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      canConfirmOrally\n      itemsToConfirm\n      registeredInsurances {\n        id\n        insuranceSystem\n        burdenRate\n        validFrom\n        validTo\n      }\n    }\n  }\n": types.MissingQualificationDocument,
    "\n  mutation DeclareQualification($patientId: Long!, $input: QualificationDeclarationInput!) {\n    declareQualification(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n": types.DeclareQualificationDocument,
    "\n  mutation UpdateDeclaration($id: Long!, $input: QualificationDeclarationInput!) {\n    updateQualificationDeclaration(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateDeclarationDocument,
    "\n  fragment QualificationAnswer on QualificationResult {\n    message\n    check {\n      id\n      result\n      appliedAt\n    }\n    qualification {\n      name\n      kana\n      birthDate\n      sex\n      isUncommissioned\n    }\n    patient {\n      id\n      name\n      patientNumber\n    }\n    differences {\n      item\n      registered\n      fetched\n    }\n  }\n": types.QualificationAnswerFragmentDoc,
    "\n  mutation PlaceCard($qualification: QualificationInput!) {\n    placeSimulatedCard(qualification: $qualification)\n  }\n": types.PlaceCardDocument,
    "\n  mutation CheckByCard {\n    checkQualificationByCard {\n      ...QualificationAnswer\n    }\n  }\n": types.CheckByCardDocument,
    "\n  mutation CheckByNumber($inquiry: QualificationInquiryInput!) {\n    checkQualificationByNumber(inquiry: $inquiry) {\n      ...QualificationAnswer\n    }\n  }\n": types.CheckByNumberDocument,
    "\n  mutation LinkCheck($checkId: Long!, $patientId: Long!) {\n    linkQualificationCheck(checkId: $checkId, patientId: $patientId) {\n      ...QualificationAnswer\n    }\n  }\n": types.LinkCheckDocument,
    "\n  mutation ApplyQualification($checkId: Long!) {\n    applyQualification(checkId: $checkId) {\n      id\n    }\n  }\n": types.ApplyQualificationDocument,
    "\n  mutation RegisterSession($patientId: Long!, $input: SessionInput!) {\n    registerSession(patientId: $patientId, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n": types.RegisterSessionDocument,
    "\n  mutation UpdateSession($id: Long!, $input: SessionInput!) {\n    updateSession(id: $id, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n": types.UpdateSessionDocument,
    "\n  query SameDaySessions($on: Date!, $patientId: Long!) {\n    sessions(on: $on, patientId: $patientId) {\n      session {\n        id\n        status\n        scheduledAt\n      }\n      visitPurpose {\n        id\n        name\n      }\n    }\n  }\n": types.SameDaySessionsDocument,
    "\n  mutation CancelSession($id: Long!) {\n    cancelSession(id: $id)\n  }\n": types.CancelSessionDocument,
    "\n  query QualificationState($patientId: Long!, $yearMonth: String!) {\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      openDeclarations {\n        ...Declaration\n      }\n    }\n    unverifiedClaim(patientId: $patientId, yearMonth: $yearMonth) {\n      kind\n      insurerNumber\n      symbol\n      number\n      remarks\n      missingItems\n      insurance {\n        id\n      }\n    }\n  }\n\n  fragment Declaration on QualificationDeclaration {\n    id\n    isOral\n    content\n    insuranceKind\n    insurerName\n    employerName\n    address\n    phone\n    contactedOn\n    claimInsuranceId\n  }\n": types.QualificationStateDocument,
    "\n  mutation ConfirmManually($patientId: Long!) {\n    confirmInsuranceManually(patientId: $patientId, targetKind: \"保険証\") {\n      id\n    }\n  }\n": types.ConfirmManuallyDocument,
    "\n  query Sessions($on: Date!, $doctorId: Long) {\n    sessions(on: $on, doctorId: $doctorId) {\n      ...SessionRow\n    }\n  }\n\n  fragment SessionRow on SessionView {\n    session {\n      id\n      status\n      scheduledAt\n      patientMemo\n      countsAsVisitDay\n    }\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n      birthDate\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    visitPurpose {\n      id\n      name\n    }\n    doctor {\n      id\n      name\n    }\n    qualification {\n      insuranceConfirmedAt\n      hasOpenDeclaration\n      lastCheck {\n        checkedAt\n        method\n        result\n      }\n    }\n  }\n": types.SessionsDocument,
    "\n  query CardOwner($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n": types.CardOwnerDocument,
    "\n  mutation RegisterUnverified($patientId: Long!, $yearMonth: String!, $input: UnverifiedInsuranceInput!) {\n    registerUnverifiedInsurance(patientId: $patientId, yearMonth: $yearMonth, input: $input) {\n      id\n    }\n  }\n": types.RegisterUnverifiedDocument,
    "\n  fragment DraftFields on AiDraftView {\n    notice\n    madeBy\n    draft {\n      id\n      kind\n      draft\n      transcript\n    }\n    vitals {\n      name\n      value\n    }\n  }\n": types.DraftFieldsFragmentDoc,
    "\n  mutation UpdateAiDraft($id: Long!, $draft: String!, $vitals: [HeardVitalInput!]) {\n    updateAiDraft(id: $id, draft: $draft, vitals: $vitals) {\n      notice\n    }\n  }\n": types.UpdateAiDraftDocument,
    "\n  mutation ConfirmAiDraft($id: Long!, $input: ConfirmDraftInput!) {\n    confirmAiDraft(id: $id, input: $input) {\n      confirmedBy\n    }\n  }\n": types.ConfirmAiDraftDocument,
    "\n  mutation DiscardAiDraft($id: Long!) {\n    discardAiDraft(id: $id) {\n      notice\n    }\n  }\n": types.DiscardAiDraftDocument,
    "\n  query RecordChoices {\n    clinicalDocumentTypes {\n      id\n      name\n    }\n    recordTemplates {\n      id\n      name\n      content\n      clinicalDocumentTypeId\n    }\n  }\n": types.RecordChoicesDocument,
    "\n  mutation AddInpatientRecord($hospitalizationId: Long!, $input: InpatientRecordInput!) {\n    addInpatientRecord(hospitalizationId: $hospitalizationId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": types.AddInpatientRecordDocument,
    "\n  mutation UpdateInpatientRecord($id: Long!, $input: InpatientRecordInput!) {\n    updateInpatientRecord(id: $id, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": types.UpdateInpatientRecordDocument,
    "\n  query NursingPlans($patientId: Long!) {\n    nursingPlans(patientId: $patientId) {\n      plan {\n        id\n        plan\n        startedAt\n        endedAt\n        endReason\n      }\n      problem {\n        ...ProblemName\n      }\n    }\n  }\n\n  fragment ProblemName on NursingProblem {\n    id\n    largeItem\n    middleItem\n    smallItem\n  }\n": types.NursingPlansDocument,
    "\n  query NursingProblems {\n    nursingProblems {\n      ...ProblemName\n      template\n    }\n  }\n": types.NursingProblemsDocument,
    "\n  mutation RegisterNursingPlan($patientId: Long!, $input: NursingPlanInput!) {\n    registerNursingPlan(patientId: $patientId, input: $input) {\n      plan {\n        id\n      }\n    }\n  }\n": types.RegisterNursingPlanDocument,
    "\n  mutation UpdateNursingPlan($id: Long!, $plan: String!) {\n    updateNursingPlan(id: $id, plan: $plan) {\n      plan {\n        id\n      }\n    }\n  }\n": types.UpdateNursingPlanDocument,
    "\n  mutation EndNursingPlan($id: Long!, $endedAt: DateTime!, $reason: String!) {\n    endNursingPlan(id: $id, endedAt: $endedAt, reason: $reason) {\n      plan {\n        id\n      }\n    }\n  }\n": types.EndNursingPlanDocument,
    "\n  query InpatientRecords($hospitalizationId: Long!) {\n    inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {\n      aiConfirmedBy\n      author {\n        name\n      }\n      type {\n        id\n        name\n      }\n      record {\n        ...RecordDocument\n        format\n        hospitalizationId\n      }\n    }\n  }\n": types.InpatientRecordsDocument,
    "\n  query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {\n    outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {\n      record {\n        ...RecordDocument\n      }\n    }\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n": types.OutpatientRecordsDocument,
    "\n  mutation DraftFromRecording($patientId: Long!, $kind: AiDraftKind!, $keys: [String!]!) {\n    draftFromRecording(patientId: $patientId, kind: $kind, recordingKeys: $keys) {\n      ...DraftFields\n    }\n  }\n": types.DraftFromRecordingDocument,
    "\n  mutation DeleteInpatientRecord($id: Long!) {\n    deleteInpatientRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n": types.DeleteInpatientRecordDocument,
    "\n  mutation ReopenNursingPlan($id: Long!) {\n    reopenNursingPlan(id: $id) {\n      plan {\n        id\n      }\n    }\n  }\n": types.ReopenNursingPlanDocument,
    "\n  mutation DeleteRehabilitationRecord($id: Long!) {\n    deleteRehabilitationRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n": types.DeleteRehabilitationRecordDocument,
    "\n  query RehabilitationProgress($orderId: Long!) {\n    rehabilitationProgress(orderId: $orderId) {\n      order {\n        order {\n          id\n        }\n      }\n      remainingDays\n      earlyAdditionRemainingDays\n      records {\n        notice\n        therapistName\n        procedure {\n          name\n        }\n        record {\n          id\n          startedAt\n          endedAt\n          units\n          content\n          isDeleted\n        }\n      }\n    }\n  }\n": types.RehabilitationProgressDocument,
    "\n  mutation RecordRehabilitation($orderId: Long!, $input: RehabilitationRecordInput!) {\n    recordRehabilitation(orderId: $orderId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n": types.RecordRehabilitationDocument,
    "\n  query DocumentRevisions($documentId: Long!) {\n    documentRevisions(clinicalDocumentId: $documentId) {\n      editedBy {\n        name\n      }\n      revision {\n        id\n        content\n        editedAt\n      }\n    }\n  }\n": types.DocumentRevisionsDocument,
    "\n  mutation DraftSummary($patientId: Long!, $kind: AiDraftKind!, $from: Date!, $to: Date!) {\n    draftSummary(patientId: $patientId, kind: $kind, from: $from, to: $to) {\n      ...DraftFields\n    }\n  }\n": types.DraftSummaryDocument,
    "\n  mutation AcceptOrders($ids: [Long!]!) {\n    acceptOrders(ids: $ids) {\n      doctorName\n    }\n  }\n": types.AcceptOrdersDocument,
    "\n  mutation ApproveAll($orderIds: [Long!]!, $confirmationRequestIds: [Long!]!) {\n    approveAll(orderIds: $orderIds, confirmationRequestIds: $confirmationRequestIds) {\n      orders\n      confirmations\n    }\n  }\n": types.ApproveAllDocument,
    "\n  mutation DiscardChange($id: Long!) {\n    decideConfirmation(id: $id, isApproved: false) {\n      id\n    }\n  }\n": types.DiscardChangeDocument,
    "\n  query InjectionLabelPreview($patientId: Long!, $date: Date!) {\n    labelPreview(kind: \"注射ラベル\", patientId: $patientId, date: $date) {\n      isAlreadyPrinted\n      task {\n        task {\n          id\n        }\n      }\n    }\n  }\n": types.InjectionLabelPreviewDocument,
    "\n  mutation PrintInjectionLabels($patientId: Long!, $date: Date!, $taskIds: [Long!]!) {\n    printLabels(kind: \"注射ラベル\", patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        id\n        code\n      }\n      patient {\n        ...RequestPatient\n      }\n      task {\n        wardName\n        roomName\n        task {\n          ...TaskFields\n        }\n        rp {\n          ...RpFields\n        }\n      }\n    }\n  }\n": types.PrintInjectionLabelsDocument,
    "\n  mutation RequestOrderCorrection($id: Long!, $reason: String!) {\n    requestOrderCorrection(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n": types.RequestOrderCorrectionDocument,
    "\n  mutation RequestOrderRevision($id: Long!, $reason: String!) {\n    requestOrderRevision(orderId: $id, reason: $reason) {\n      wardName\n    }\n  }\n": types.RequestOrderRevisionDocument,
    "\n  mutation ReceiveAtDepartment($orderId: Long!) {\n    receiveAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n": types.ReceiveAtDepartmentDocument,
    "\n  mutation PerformAtDepartment($orderId: Long!) {\n    performAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n": types.PerformAtDepartmentDocument,
    "\n  mutation CancelDepartmentReception($orderId: Long!, $reason: String) {\n    cancelDepartmentReception(orderId: $orderId, reason: $reason) {\n      wardName\n    }\n  }\n": types.CancelDepartmentReceptionDocument,
    "\n  fragment RequestPatient on Patient {\n    id\n    patientNumber\n    name\n  }\n": types.RequestPatientFragmentDoc,
    "\n  fragment DepartmentOrderFields on DepartmentOrderView {\n    wardName\n    roomName\n    receivedByName\n    performedByName\n    patient {\n      ...RequestPatient\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    reception {\n      status\n      receivedAt\n      performedAt\n    }\n    order {\n      ...OrderFields\n    }\n  }\n": types.DepartmentOrderFieldsFragmentDoc,
    "\n  query Requests($date: Date!) {\n    orderRequests(statuses: [\"未承認\", \"取消未承認\", \"未受諾\", \"準備中\", \"取消済\"]) {\n      wardName\n      roomName\n      changes\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      request {\n        ...OrderFields\n      }\n      previous {\n        ...OrderFields\n      }\n    }\n    confirmationRequests(status: \"未確認\") {\n      id\n      doctorId\n      requestedByName\n      editedAt\n      scope\n      currentContent\n      previousContent\n      diseaseName\n      diseaseStartDate\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n    }\n    laboratory: departmentOrders(department: \"検査\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    radiology: departmentOrders(department: \"放射\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    accidentCertificatesToConfirm {\n      patient {\n        ...RequestPatient\n      }\n      accident {\n        id\n        accidentDate\n      }\n      certificate {\n        certificate {\n          id\n          doctorId\n          periodStart\n          periodEnd\n          course\n        }\n      }\n    }\n    scheduledTasks(from: $date) {\n      status\n      performerName\n      wardName\n      roomName\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      order {\n        doctorId\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n    }\n  }\n": types.RequestsDocument,
    "\n  query WorkCounts($statuses: [OrderStatus!], $kinds: [OrderKind!], $doctorId: Long, $isDoctor: Boolean!) {\n    orderRequests(statuses: $statuses, kinds: $kinds, doctorId: $doctorId) {\n      request {\n        order {\n          id\n          status\n        }\n      }\n    }\n    confirmationRequests(doctorId: $doctorId, status: \"未確認\") @include(if: $isDoctor) {\n      currentContent\n      diseaseName\n    }\n    accidentCertificatesToConfirm @include(if: $isDoctor) {\n      certificate {\n        certificate {\n          id\n        }\n      }\n    }\n  }\n": types.WorkCountsDocument,
    "\n  query AccidentFeeItems {\n    accidentFeeItems(includesAll: true) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n      statementColumn\n      usesTechnicalRate\n      categoryCode\n      replacesSectionCode\n      maxDays\n      maxTimes\n      basis\n      validFrom\n      validTo\n    }\n  }\n": types.AccidentFeeItemsDocument,
    "\n  mutation RegisterAccidentFeeItem($input: AccidentFeeItemInput!) {\n    registerAccidentFeeItem(input: $input) {\n      id\n    }\n  }\n": types.RegisterAccidentFeeItemDocument,
    "\n  mutation ChangeAccidentFeeItem($id: Long!, $effectiveFrom: Date!, $input: AccidentFeeItemInput!) {\n    changeAccidentFeeItem(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeAccidentFeeItemDocument,
    "\n  mutation EndAccidentFeeItem($id: Long!, $lastDay: Date!) {\n    endAccidentFeeItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndAccidentFeeItemDocument,
    "\n  query AutoLiabilityStandards {\n    autoLiabilityStandards {\n      standard {\n        id\n        method\n        technicalUnitPrice\n        medicineUnitPrice\n        technicalRatePercent\n        certificateServiceId\n        statementServiceId\n        residualCertificateServiceId\n        validFrom\n        validTo\n      }\n      certificateService {\n        name\n        priceWithTax\n      }\n      statementService {\n        name\n        priceWithTax\n      }\n      residualCertificateService {\n        name\n        priceWithTax\n      }\n      exceptions {\n        code\n        name\n        itemClass {\n          id\n          medicalProcedureMasterId\n          equipmentMasterId\n          sectionCode\n          statementColumn\n          note\n        }\n      }\n      registeredByName\n    }\n  }\n": types.AutoLiabilityStandardsDocument,
    "\n  query DocumentFees($on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      category\n      priceWithTax\n    }\n  }\n": types.DocumentFeesDocument,
    "\n  query VerifyAutoLiabilityStandard($input: AutoLiabilityStandardInput!) {\n    verifyAutoLiabilityStandard(input: $input) {\n      number\n      description\n      isMatched\n      actual {\n        technical\n        medicine\n        examination\n        other\n        total\n      }\n      expected {\n        total\n      }\n      withStandard {\n        total\n      }\n    }\n  }\n": types.VerifyAutoLiabilityStandardDocument,
    "\n  mutation RegisterAutoLiabilityStandard($effectiveFrom: Date!, $input: AutoLiabilityStandardInput!) {\n    registerAutoLiabilityStandard(effectiveFrom: $effectiveFrom, input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n": types.RegisterAutoLiabilityStandardDocument,
    "\n  mutation SetStatementColumnExceptions($standardId: Long!, $exceptions: [StatementColumnExceptionInput!]!) {\n    setStatementColumnExceptions(standardId: $standardId, exceptions: $exceptions) {\n      standard {\n        id\n      }\n    }\n  }\n": types.SetStatementColumnExceptionsDocument,
    "\n  query CalculationRulePage(\n    $revisionId: Long!\n    $page: Int!\n    $size: Int!\n    $keyword: String\n    $ruleType: CalculationRuleRuleType\n  ) {\n    calculationRulePage(\n      scoreTableRevisionId: $revisionId\n      page: $page\n      size: $size\n      keyword: $keyword\n      ruleType: $ruleType\n    ) {\n      total\n      rows {\n        rule {\n          id\n          ruleType\n          requirement\n          unit\n          maxCount\n          countScope\n          startPoint\n          maxDays\n          ratePercent\n          ageFrom\n          ageTo\n          timeCondition\n          referenceDate\n          needsRecord\n          needsDocument\n          note\n          source\n        }\n        procedure {\n          code\n          name\n        }\n        relatedProcedure {\n          code\n          name\n        }\n      }\n    }\n  }\n": types.CalculationRulePageDocument,
    "\n  query RuleFields($ruleType: CalculationRuleRuleType!) {\n    ruleFields(ruleType: $ruleType) {\n      name\n      isRequired\n      meaning\n    }\n  }\n": types.RuleFieldsDocument,
    "\n  mutation RegisterCalculationRule($input: CalculationRuleInput!) {\n    registerCalculationRule(input: $input) {\n      id\n    }\n  }\n": types.RegisterCalculationRuleDocument,
    "\n  mutation UpdateCalculationRule($id: Long!, $input: CalculationRuleInput!) {\n    updateCalculationRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateCalculationRuleDocument,
    "\n  mutation DeleteCalculationRule($id: Long!) {\n    deleteCalculationRule(ruleId: $id)\n  }\n": types.DeleteCalculationRuleDocument,
    "\n  mutation CopyCalculationRules($from: Long!, $to: Long!) {\n    copyCalculationRules(fromRevisionId: $from, toRevisionId: $to) {\n      copied\n      copiedOrderCosts\n      abolished {\n        ruleType\n        medicalProcedureMasterId\n        source\n      }\n      abolishedOrderCosts {\n        source\n      }\n    }\n  }\n": types.CopyCalculationRulesDocument,
    "\n  query ChargedMedicines($on: Date!) {\n    chargeStandards(on: $on) {\n      otcSimilarMedicines {\n        id\n        medicineMasterId\n        quarterPrice\n        insuredPrice\n        isExemptForPregnancy\n        isExemptForLactation\n        longTermCondition\n        effectiveFrom\n        effectiveTo\n      }\n      otcExemptIndications {\n        id\n        otcSimilarMedicineId\n        indication\n      }\n      longListedMedicines {\n        id\n        medicineMasterId\n        highestGenericPrice\n        halfDifference\n        insuredPrice\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": types.ChargedMedicinesDocument,
    "\n  mutation UpdateOtcSimilarMedicines(\n    $effectiveFrom: Date!\n    $rows: [OtcSimilarMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateOtcSimilarMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n": types.UpdateOtcSimilarMedicinesDocument,
    "\n  mutation UpdateLongListedMedicines(\n    $effectiveFrom: Date!\n    $rows: [LongListedMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateLongListedMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n": types.UpdateLongListedMedicinesDocument,
    "\n  mutation RegisterOtcExemptIndications($id: Long!, $indications: [OtcExemptIndicationInput!]!) {\n    registerOtcExemptIndications(otcSimilarMedicineId: $id, indications: $indications) {\n      id\n    }\n  }\n": types.RegisterOtcExemptIndicationsDocument,
    "\n  query ProcedureName($code: String!, $date: Date!) {\n    procedureOn(code: $code, date: $date) {\n      name\n    }\n  }\n": types.ProcedureNameDocument,
    "\n  query MedicineName($code: String!, $date: Date!) {\n    medicineOn(code: $code, date: $date) {\n      name\n    }\n  }\n": types.MedicineNameDocument,
    "\n  query ChargeStandards($on: Date!) {\n    chargeStandards(on: $on) {\n      copaymentLimits {\n        id\n        ageGroup\n        incomeCategory\n        baseAmount\n        baseMedicalCost\n        multipleAmount\n        outpatientAmount\n        outpatientAnnualAmount\n        annualAmount\n        effectiveFrom\n        effectiveTo\n      }\n      mealFees {\n        id\n        kind\n        incomeCategory\n        amount\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": types.ChargeStandardsDocument,
    "\n  mutation UpdateCopaymentLimits($effectiveFrom: Date!, $rows: [CopaymentLimitInput!]!, $abolished: [String!]!) {\n    updateCopaymentLimits(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n": types.UpdateCopaymentLimitsDocument,
    "\n  mutation UpdateMealFees($effectiveFrom: Date!, $rows: [MealFeeInput!]!, $abolished: [String!]!) {\n    updateMealFees(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n": types.UpdateMealFeesDocument,
    "\n  query HospitalSettings {\n    hospitalSettings {\n      medicalInstitution {\n        name\n        institutionCode\n        address\n        phoneNumber\n        accidentInsuranceCode\n        administratorName\n        annualAmbulanceCount\n        isRefillEnabled\n        isTaxExempt\n        taxExemptFrom\n        outpatientDocuments\n        overdueAfterMinutes\n        skipsZeroInvoice\n        hintStartedOn\n      }\n      wards {\n        ward {\n          id\n          name\n          wardType\n          isCommunityCare\n          isDpc\n          validFrom\n          validTo\n        }\n        rooms {\n          id\n          name\n          bedCount\n          areaPerBed\n          roomCharge\n          memo\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n": types.HospitalSettingsDocument,
    "\n  mutation UpdateMedicalInstitution($input: MedicalInstitutionInput!) {\n    updateMedicalInstitution(input: $input) {\n      id\n    }\n  }\n": types.UpdateMedicalInstitutionDocument,
    "\n  mutation RegisterWard($input: WardInput!) {\n    registerWard(input: $input) {\n      id\n    }\n  }\n": types.RegisterWardDocument,
    "\n  mutation ChangeWard($id: Long!, $effectiveFrom: Date!, $input: WardInput!) {\n    changeWard(wardId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeWardDocument,
    "\n  mutation EndWard($id: Long!, $lastDay: Date!) {\n    endWard(wardId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndWardDocument,
    "\n  mutation RegisterRoom($wardId: Long!, $input: RoomInput!) {\n    registerRoom(wardId: $wardId, input: $input) {\n      id\n    }\n  }\n": types.RegisterRoomDocument,
    "\n  mutation ChangeRoom($id: Long!, $effectiveFrom: Date!, $input: RoomInput!) {\n    changeRoom(roomId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeRoomDocument,
    "\n  mutation EndRoom($id: Long!, $lastDay: Date!) {\n    endRoom(roomId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndRoomDocument,
    "\n  query AllDepartments {\n    departments(includesAll: true) {\n      id\n      name\n      validFrom\n      validTo\n    }\n  }\n": types.AllDepartmentsDocument,
    "\n  mutation RegisterDepartment($input: DepartmentInput!) {\n    registerDepartment(input: $input) {\n      id\n    }\n  }\n": types.RegisterDepartmentDocument,
    "\n  mutation ChangeDepartment($id: Long!, $effectiveFrom: Date!, $input: DepartmentInput!) {\n    changeDepartment(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeDepartmentDocument,
    "\n  mutation EndDepartment($id: Long!, $lastDay: Date!) {\n    endDepartment(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndDepartmentDocument,
    "\n  mutation ImportDepartments($csv: String!, $isCheckOnly: Boolean!) {\n    importDepartments(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportDepartmentsDocument,
    "\n  query AllVisitPurposes {\n    visitPurposes(includesAll: true) {\n      id\n      name\n      sortOrder\n      validFrom\n      validTo\n    }\n  }\n": types.AllVisitPurposesDocument,
    "\n  mutation RegisterVisitPurpose($input: VisitPurposeInput!) {\n    registerVisitPurpose(input: $input) {\n      id\n    }\n  }\n": types.RegisterVisitPurposeDocument,
    "\n  mutation ChangeVisitPurpose($id: Long!, $effectiveFrom: Date!, $input: VisitPurposeInput!) {\n    changeVisitPurpose(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeVisitPurposeDocument,
    "\n  mutation EndVisitPurpose($id: Long!, $lastDay: Date!) {\n    endVisitPurpose(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndVisitPurposeDocument,
    "\n  mutation ImportVisitPurposes($csv: String!, $isCheckOnly: Boolean!) {\n    importVisitPurposes(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportVisitPurposesDocument,
    "\n  query AllPaymentMethods {\n    paymentMethods(includesAll: true) {\n      id\n      name\n      sortOrder\n      isDefaultOutpatient\n      isDefaultInpatient\n      validFrom\n      validTo\n    }\n  }\n": types.AllPaymentMethodsDocument,
    "\n  mutation RegisterPaymentMethod($input: PaymentMethodInput!) {\n    registerPaymentMethod(input: $input) {\n      id\n    }\n  }\n": types.RegisterPaymentMethodDocument,
    "\n  mutation ChangePaymentMethod($id: Long!, $effectiveFrom: Date!, $input: PaymentMethodInput!) {\n    changePaymentMethod(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangePaymentMethodDocument,
    "\n  mutation EndPaymentMethod($id: Long!, $lastDay: Date!) {\n    endPaymentMethod(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndPaymentMethodDocument,
    "\n  mutation ImportPaymentMethods($csv: String!, $isCheckOnly: Boolean!) {\n    importPaymentMethods(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportPaymentMethodsDocument,
    "\n  query AllNonInsuredServices {\n    nonInsuredServices(includesAll: true) {\n      id\n      name\n      category\n      selectiveKind\n      needsConsent\n      isPosted\n      priceWithTax\n      taxRate\n      validFrom\n      validTo\n    }\n  }\n": types.AllNonInsuredServicesDocument,
    "\n  mutation RegisterNonInsuredService($input: NonInsuredServiceInput!) {\n    registerNonInsuredService(input: $input) {\n      id\n    }\n  }\n": types.RegisterNonInsuredServiceDocument,
    "\n  mutation ChangeNonInsuredService($id: Long!, $effectiveFrom: Date!, $input: NonInsuredServiceInput!) {\n    changeNonInsuredService(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeNonInsuredServiceDocument,
    "\n  mutation EndNonInsuredService($id: Long!, $lastDay: Date!) {\n    endNonInsuredService(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndNonInsuredServiceDocument,
    "\n  mutation ImportNonInsuredServices($csv: String!, $isCheckOnly: Boolean!) {\n    importNonInsuredServices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportNonInsuredServicesDocument,
    "\n  query AllDosageUsages {\n    dosageUsages(includesAll: true) {\n      id\n      name\n      isAsNeeded\n      validFrom\n      validTo\n    }\n  }\n": types.AllDosageUsagesDocument,
    "\n  mutation RegisterDosageUsage($input: DosageUsageInput!) {\n    registerDosageUsage(input: $input) {\n      id\n    }\n  }\n": types.RegisterDosageUsageDocument,
    "\n  mutation ChangeDosageUsage($id: Long!, $effectiveFrom: Date!, $input: DosageUsageInput!) {\n    changeDosageUsage(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeDosageUsageDocument,
    "\n  mutation EndDosageUsage($id: Long!, $lastDay: Date!) {\n    endDosageUsage(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndDosageUsageDocument,
    "\n  mutation ImportDosageUsages($csv: String!, $isCheckOnly: Boolean!) {\n    importDosageUsages(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportDosageUsagesDocument,
    "\n  query AllLabTests {\n    labTests(includesAll: true) {\n      id\n      name\n      formalName\n      kana\n      jlac10Code\n      testCode\n      parentTestId\n      medicalProcedureMasterId\n      isOrderable\n      isClaimable\n      isExternal\n      laboratoryName\n      resultCategory\n      sortOrder\n      unit\n      decimalPlaces\n      maleLowerLimit\n      maleUpperLimit\n      femaleLowerLimit\n      femaleUpperLimit\n      validFrom\n      validTo\n    }\n  }\n": types.AllLabTestsDocument,
    "\n  mutation RegisterLabTest($input: LabTestInput!) {\n    registerLabTest(input: $input) {\n      id\n    }\n  }\n": types.RegisterLabTestDocument,
    "\n  mutation ChangeLabTest($id: Long!, $effectiveFrom: Date!, $input: LabTestInput!) {\n    changeLabTest(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeLabTestDocument,
    "\n  mutation EndLabTest($id: Long!, $lastDay: Date!) {\n    endLabTest(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndLabTestDocument,
    "\n  query AllLabTestGroups {\n    labTestGroups {\n      group {\n        id\n        name\n      }\n      labTests {\n        id\n        name\n      }\n    }\n  }\n": types.AllLabTestGroupsDocument,
    "\n  mutation RegisterLabTestGroup($name: String!, $labTestIds: [Long!]!) {\n    registerLabTestGroup(name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n": types.RegisterLabTestGroupDocument,
    "\n  mutation UpdateLabTestGroup($id: Long!, $name: String!, $labTestIds: [Long!]!) {\n    updateLabTestGroup(id: $id, name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n": types.UpdateLabTestGroupDocument,
    "\n  query AdoptedMedicines {\n    facilityMedicines(includesAll: true) {\n      isUsable\n      facilityMedicine {\n        id\n        name\n        kana\n        searchKeyword\n        dosageForms\n        unit\n        bloodKind\n        bloodUnitsPerBag\n        bloodVolumeMl\n        bloodSourceVolumeMl\n        validFrom\n        validTo\n      }\n      medicine {\n        code\n        name\n        price\n        unit\n      }\n    }\n  }\n": types.AdoptedMedicinesDocument,
    "\n  mutation RegisterFacilityMedicine($input: FacilityMedicineInput!) {\n    registerFacilityMedicine(input: $input) {\n      id\n    }\n  }\n": types.RegisterFacilityMedicineDocument,
    "\n  mutation ChangeFacilityMedicine($id: Long!, $effectiveFrom: Date!, $input: FacilityMedicineInput!) {\n    changeFacilityMedicine(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeFacilityMedicineDocument,
    "\n  mutation EndFacilityMedicine($id: Long!, $lastDay: Date!) {\n    endFacilityMedicine(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndFacilityMedicineDocument,
    "\n  mutation ImportFacilityMedicines($csv: String!, $isCheckOnly: Boolean!) {\n    importFacilityMedicines(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportFacilityMedicinesDocument,
    "\n  query PreviewNationalMasters($files: NationalMasterFilesInput!) {\n    previewNationalMasters(files: $files) {\n      problems\n      differences {\n        master\n        code\n        change\n        before\n        after\n      }\n    }\n  }\n": types.PreviewNationalMastersDocument,
    "\n  mutation ImportNationalMasters($files: NationalMasterFilesInput!) {\n    importNationalMasters(files: $files) {\n      id\n    }\n  }\n": types.ImportNationalMastersDocument,
    "\n  mutation ImportDpcMasters($files: DpcFilesInput!) {\n    importDpcMasters(files: $files) {\n      classifications\n      definitions\n      codingChecks\n    }\n  }\n": types.ImportDpcMastersDocument,
    "\n  query ProcedureNames($ids: [Long!]!) {\n    medicalProcedures(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n": types.ProcedureNamesDocument,
    "\n  query MedicineNames($ids: [Long!]!) {\n    medicines(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n": types.MedicineNamesDocument,
    "\n  query CommentNames($ids: [Long!]!) {\n    comments(ids: $ids) {\n      id\n      code\n      name: text\n    }\n  }\n": types.CommentNamesDocument,
    "\n  query VerifyRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    verifyRevision(revisionId: $id, examples: $examples) {\n      examples\n      differences {\n        source\n        item\n        expected\n        actual\n        basis\n      }\n    }\n  }\n": types.VerifyRevisionDocument,
    "\n  mutation ConfirmRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    confirmRevision(revisionId: $id, examples: $examples) {\n      revision {\n        id\n      }\n    }\n  }\n": types.ConfirmRevisionDocument,
    "\n  query AccountingsToRecalculate($id: Long!) {\n    accountingsToRecalculate(revisionId: $id) {\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      yearMonth\n    }\n  }\n": types.AccountingsToRecalculateDocument,
    "\n  query HospitalCoefficient($on: Date!) {\n    dpcHospitalCoefficient(on: $on) {\n      total\n      coefficient {\n        basic\n        function1\n        function2\n        emergency\n        transition\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n": types.HospitalCoefficientDocument,
    "\n  mutation RegisterDpcHospitalCoefficient($effectiveFrom: Date!, $input: CoefficientInput!) {\n    registerDpcHospitalCoefficient(effectiveFrom: $effectiveFrom, input: $input) {\n      total\n    }\n  }\n": types.RegisterDpcHospitalCoefficientDocument,
    "\n  query AllOrderCostRules($revisionId: Long!) {\n    orderCostRules(scoreTableRevisionId: $revisionId) {\n      id\n      orderKind\n      requirement\n      role\n      quantityBasis\n      medicalProcedureMasterId\n      commentMasterId\n      source\n    }\n  }\n": types.AllOrderCostRulesDocument,
    "\n  query OrderCostConditions($kind: OrderCostRuleOrderKind!) {\n    orderCostConditions(orderKind: $kind) {\n      name\n      values\n    }\n  }\n": types.OrderCostConditionsDocument,
    "\n  mutation RegisterOrderCostRule($input: OrderCostRuleInput!) {\n    registerOrderCostRule(input: $input) {\n      id\n    }\n  }\n": types.RegisterOrderCostRuleDocument,
    "\n  mutation UpdateOrderCostRule($id: Long!, $input: OrderCostRuleInput!) {\n    updateOrderCostRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateOrderCostRuleDocument,
    "\n  mutation DeleteOrderCostRule($id: Long!) {\n    deleteOrderCostRule(ruleId: $id)\n  }\n": types.DeleteOrderCostRuleDocument,
    "\n  query AllMealItems {\n    mealItems(includesAll: true) {\n      id\n      category\n      name\n      isNone\n      isSpecialDiet\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": types.AllMealItemsDocument,
    "\n  mutation RegisterMealItem($input: MealItemInput!) {\n    registerMealItem(input: $input) {\n      id\n    }\n  }\n": types.RegisterMealItemDocument,
    "\n  mutation UpdateMealItem($id: Long!, $input: MealItemChangeInput!) {\n    updateMealItem(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateMealItemDocument,
    "\n  mutation EndMealItem($id: Long!, $lastDay: Date!) {\n    endMealItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndMealItemDocument,
    "\n  mutation ImportMealItems($csv: String!, $isCheckOnly: Boolean!) {\n    importMealItems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportMealItemsDocument,
    "\n  query AllImagingDevices {\n    imagingDevices(includesAll: true) {\n      id\n      name\n      method\n      performance\n      facilityNotation\n      isDigital\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": types.AllImagingDevicesDocument,
    "\n  mutation RegisterImagingDevice($input: ImagingDeviceInput!) {\n    registerImagingDevice(input: $input) {\n      id\n    }\n  }\n": types.RegisterImagingDeviceDocument,
    "\n  mutation ChangeImagingDevice($id: Long!, $effectiveFrom: Date!, $input: ImagingDeviceInput!) {\n    changeImagingDevice(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeImagingDeviceDocument,
    "\n  mutation EndImagingDevice($id: Long!, $lastDay: Date!) {\n    endImagingDevice(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndImagingDeviceDocument,
    "\n  mutation ImportImagingDevices($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingDevices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportImagingDevicesDocument,
    "\n  query ImagingPerformances($method: ImagingDeviceMethod!) {\n    imagingPerformances(method: $method)\n  }\n": types.ImagingPerformancesDocument,
    "\n  query AllImagingOptions {\n    imagingOptions(includesAll: true) {\n      id\n      kind\n      method\n      name\n      diagnosisClass\n      partGroup\n      hasLaterality\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n": types.AllImagingOptionsDocument,
    "\n  mutation RegisterImagingOption($input: ImagingOptionInput!) {\n    registerImagingOption(input: $input) {\n      id\n    }\n  }\n": types.RegisterImagingOptionDocument,
    "\n  mutation ChangeImagingOption($id: Long!, $effectiveFrom: Date!, $input: ImagingOptionInput!) {\n    changeImagingOption(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n": types.ChangeImagingOptionDocument,
    "\n  mutation EndImagingOption($id: Long!, $lastDay: Date!) {\n    endImagingOption(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndImagingOptionDocument,
    "\n  mutation ImportImagingOptions($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingOptions(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportImagingOptionsDocument,
    "\n  query AllPublicSubsidies {\n    publicSubsidies {\n      subsidy {\n        id\n        lawNumber\n        name\n        issuer\n        regionCode\n        appliesToOutpatient\n        appliesToInpatient\n        mealSubsidy\n        isCeilingManaged\n        isRefundLater\n        showsOnReceipt\n        validFrom\n        validTo\n      }\n      burdenRules {\n        scope\n        incomeCategory\n        calculationType\n        burdenRate\n        burdenNumerator\n        burdenDenominator\n        timeCondition\n        counterRounding\n        claimRounding\n        dailyLimit\n        monthlyLimit\n        monthlyDaysLimit\n        benefitLimit\n      }\n    }\n  }\n": types.AllPublicSubsidiesDocument,
    "\n  mutation RegisterPublicSubsidy($input: PublicSubsidyInput!) {\n    registerPublicSubsidy(input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n": types.RegisterPublicSubsidyDocument,
    "\n  mutation RevisePublicSubsidy($id: Long!, $input: PublicSubsidyInput!) {\n    revisePublicSubsidy(publicSubsidyId: $id, input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n": types.RevisePublicSubsidyDocument,
    "\n  query DocumentTypeSettings {\n    clinicalDocumentTypes {\n      id\n      name\n      isFixed\n      sortOrder\n    }\n  }\n": types.DocumentTypeSettingsDocument,
    "\n  mutation AddClinicalDocumentType($name: String!, $sortOrder: Int!) {\n    addClinicalDocumentType(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": types.AddClinicalDocumentTypeDocument,
    "\n  mutation UpdateClinicalDocumentType($id: Long!, $name: String!, $sortOrder: Int!) {\n    updateClinicalDocumentType(id: $id, name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": types.UpdateClinicalDocumentTypeDocument,
    "\n  mutation DeleteClinicalDocumentType($id: Long!) {\n    deleteClinicalDocumentType(id: $id)\n  }\n": types.DeleteClinicalDocumentTypeDocument,
    "\n  query AllMeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n        sortOrder\n      }\n      items {\n        item {\n          id\n          name\n          section\n          description\n          inputType\n          unit\n          decimalPlaces\n          aggregateMethod\n          isRequired\n          isVisibleByDefault\n          abolishedOn\n        }\n        options {\n          label\n          score\n        }\n        normalRanges {\n          ageGroup\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n": types.AllMeasurementCategoriesDocument,
    "\n  mutation RegisterMeasurementCategory($name: String!, $sortOrder: Int!) {\n    registerMeasurementCategory(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n": types.RegisterMeasurementCategoryDocument,
    "\n  mutation RegisterMeasurementItem($categoryId: Long!, $input: MeasurementItemInput!) {\n    registerMeasurementItem(measurementCategoryId: $categoryId, input: $input) {\n      id\n    }\n  }\n": types.RegisterMeasurementItemDocument,
    "\n  mutation UpdateMeasurementItem($id: Long!, $input: MeasurementItemChangeInput!) {\n    updateMeasurementItem(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateMeasurementItemDocument,
    "\n  mutation AbolishMeasurementItem($id: Long!) {\n    abolishMeasurementItem(id: $id) {\n      id\n    }\n  }\n": types.AbolishMeasurementItemDocument,
    "\n  mutation ChangeNormalRanges($id: Long!, $effectiveFrom: Date!, $ranges: [NormalRangeInput!]!) {\n    changeNormalRanges(measurementItemId: $id, effectiveFrom: $effectiveFrom, ranges: $ranges) {\n      id\n    }\n  }\n": types.ChangeNormalRangesDocument,
    "\n  query NursingProblemSettings {\n    nursingProblems {\n      id\n      largeItem\n      middleItem\n      smallItem\n      template\n    }\n  }\n": types.NursingProblemSettingsDocument,
    "\n  mutation RegisterNursingProblem($input: NursingProblemInput!) {\n    registerNursingProblem(input: $input) {\n      id\n    }\n  }\n": types.RegisterNursingProblemDocument,
    "\n  mutation UpdateNursingProblem($id: Long!, $input: NursingProblemInput!) {\n    updateNursingProblem(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateNursingProblemDocument,
    "\n  mutation RemoveNursingProblem($id: Long!) {\n    removeNursingProblem(id: $id)\n  }\n": types.RemoveNursingProblemDocument,
    "\n  mutation ImportNursingProblems($csv: String!, $isCheckOnly: Boolean!) {\n    importNursingProblems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n": types.ImportNursingProblemsDocument,
    "\n  query FolderSettings {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n": types.FolderSettingsDocument,
    "\n  mutation RegisterPatientFileFolder($name: String!) {\n    registerPatientFileFolder(name: $name) {\n      id\n    }\n  }\n": types.RegisterPatientFileFolderDocument,
    "\n  mutation RenamePatientFileFolder($id: Long!, $name: String!) {\n    renamePatientFileFolder(id: $id, name: $name) {\n      id\n    }\n  }\n": types.RenamePatientFileFolderDocument,
    "\n  mutation RemovePatientFileFolder($id: Long!) {\n    removePatientFileFolder(id: $id)\n  }\n": types.RemovePatientFileFolderDocument,
    "\n  query AllFacilityCriteria {\n    facilityCriteria {\n      id\n      notation\n      name\n      formula\n      exclusion\n      periodType\n      threshold\n      comparison\n      toleranceMonths\n      formNumber\n      rounding\n      effectiveFrom\n      effectiveTo\n    }\n  }\n": types.AllFacilityCriteriaDocument,
    "\n  mutation RegisterFacilityCriterion($input: FacilityCriterionInput!) {\n    registerFacilityCriterion(input: $input) {\n      id\n    }\n  }\n": types.RegisterFacilityCriterionDocument,
    "\n  mutation EndFacilityCriterion($id: Long!, $lastDay: Date!) {\n    endFacilityCriterion(id: $id, effectiveTo: $lastDay) {\n      id\n    }\n  }\n": types.EndFacilityCriterionDocument,
    "\n  query AllNursingNeedItems {\n    nursingNeedItems {\n      id\n      itemCode\n      points\n      maxDays\n      medicalProcedureMasterId\n      medicineMasterId\n      effectiveFrom\n    }\n  }\n": types.AllNursingNeedItemsDocument,
    "\n  mutation RegisterNursingNeedItem($input: NursingNeedItemInput!) {\n    registerNursingNeedItem(input: $input) {\n      id\n    }\n  }\n": types.RegisterNursingNeedItemDocument,
    "\n  query ScoreTableRevisions {\n    scoreTableRevisions {\n      id\n      name\n      effectiveFrom\n      status\n      confirmedAt\n    }\n  }\n": types.ScoreTableRevisionsDocument,
    "\n  query RegularPrescriptionPlans {\n    regularPrescriptionPlans {\n      schedule {\n        id\n        name\n        cycleDays\n        prescriptionWeekday\n        deadlineDaysBefore\n        deadlineTime\n        appliedFrom\n      }\n      wardIds\n      dates {\n        id\n        prescriptionDate\n        deadlineAt\n        isModified\n      }\n    }\n  }\n": types.RegularPrescriptionPlansDocument,
    "\n  mutation RegisterRegularPrescriptionSchedule($input: RegularPrescriptionScheduleInput!) {\n    registerRegularPrescriptionSchedule(input: $input) {\n      schedule {\n        id\n      }\n    }\n  }\n": types.RegisterRegularPrescriptionScheduleDocument,
    "\n  mutation AddRegularPrescriptionDate($scheduleId: Long!, $date: Date!, $deadlineAt: DateTime) {\n    addRegularPrescriptionDate(scheduleId: $scheduleId, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n": types.AddRegularPrescriptionDateDocument,
    "\n  mutation ChangeRegularPrescriptionDate($id: Long!, $date: Date!, $deadlineAt: DateTime) {\n    changeRegularPrescriptionDate(id: $id, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n": types.ChangeRegularPrescriptionDateDocument,
    "\n  mutation RemoveRegularPrescriptionDate($id: Long!) {\n    removeRegularPrescriptionDate(id: $id)\n  }\n": types.RemoveRegularPrescriptionDateDocument,
    "\n  query AllOrderSets($on: Date!) {\n    orderSets(on: $on, includesAll: true) {\n      orderSet {\n        id\n        name\n        kind\n        accountingScope\n        orderSetFolderId\n        validFrom\n        validTo\n      }\n      items {\n        itemKind\n        displayName\n        content\n      }\n    }\n    facilityMedicines(on: $on, includesAll: true) {\n      facilityMedicine {\n        id\n      }\n      medicine {\n        code\n      }\n    }\n    orderSetsWithAbolishedCodes(on: $on) {\n      orderSet {\n        id\n      }\n      codes\n    }\n    orderSetFolders {\n      id\n      name\n    }\n  }\n": types.AllOrderSetsDocument,
    "\n  query OrderSetContent($id: Long!, $on: Date!) {\n    expandOrderSet(orderSetId: $id, startDate: $on) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n": types.OrderSetContentDocument,
    "\n  mutation RegisterOrderSet($input: OrderSetInput!) {\n    registerOrderSet(input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": types.RegisterOrderSetDocument,
    "\n  mutation ChangeOrderSet($id: Long!, $effectiveFrom: Date!, $input: OrderSetInput!) {\n    changeOrderSet(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": types.ChangeOrderSetDocument,
    "\n  mutation UpdateOrderSet($id: Long!, $input: OrderSetInput!) {\n    updateOrderSet(id: $id, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n": types.UpdateOrderSetDocument,
    "\n  mutation EndOrderSet($id: Long!, $lastDay: Date!) {\n    endOrderSet(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n": types.EndOrderSetDocument,
    "\n  mutation RegisterOrderSetFolder($name: String!) {\n    registerOrderSetFolder(name: $name) {\n      id\n    }\n  }\n": types.RegisterOrderSetFolderDocument,
    "\n  query AllRecordTemplates {\n    recordTemplates {\n      id\n      name\n      clinicalDocumentTypeId\n      content\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n": types.AllRecordTemplatesDocument,
    "\n  mutation RegisterRecordTemplate($input: RecordTemplateInput!) {\n    registerRecordTemplate(input: $input) {\n      id\n    }\n  }\n": types.RegisterRecordTemplateDocument,
    "\n  mutation UpdateRecordTemplate($id: Long!, $input: RecordTemplateInput!) {\n    updateRecordTemplate(id: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateRecordTemplateDocument,
    "\n  mutation RemoveRecordTemplate($id: Long!) {\n    removeRecordTemplate(id: $id)\n  }\n": types.RemoveRecordTemplateDocument,
    "\n  query StaffSettings {\n    staffMembers {\n      permissions\n      staff {\n        id\n        name\n        kana\n        email\n        role\n        occupation\n        departmentId\n        narcoticLicenseNumber\n        joinedOn\n        retiredOn\n      }\n    }\n    doctorOccupations: occupations(role: \"医師\")\n    otherOccupations: occupations(role: \"職員\")\n  }\n": types.StaffSettingsDocument,
    "\n  mutation InviteStaff($input: StaffInput!) {\n    inviteStaff(input: $input) {\n      id\n    }\n  }\n": types.InviteStaffDocument,
    "\n  mutation UpdateStaff($id: Long!, $input: StaffChangeInput!) {\n    updateStaff(staffId: $id, input: $input) {\n      id\n    }\n  }\n": types.UpdateStaffDocument,
    "\n  mutation DeleteStaffAccount($id: Long!) {\n    deleteStaffAccount(staffId: $id) {\n      id\n    }\n  }\n": types.DeleteStaffAccountDocument,
    "\n  mutation GrantPermission($id: Long!, $permission: StaffPermissionPermission!) {\n    grantPermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n": types.GrantPermissionDocument,
    "\n  mutation RevokePermission($id: Long!, $permission: StaffPermissionPermission!) {\n    revokePermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n": types.RevokePermissionDocument,
    "\n  mutation SetSimulatedQualificationSystem($isAvailable: Boolean!) {\n    setSimulatedQualificationSystem(isAvailable: $isAvailable)\n  }\n": types.SetSimulatedQualificationSystemDocument,
    "\n  mutation SetSimulatedPaymentMachine($isAvailable: Boolean!) {\n    setSimulatedPaymentMachine(isAvailable: $isAvailable)\n  }\n": types.SetSimulatedPaymentMachineDocument,
    "\n  query SimulatorStatus {\n    simulatorStatus {\n      claimRejection\n      isPaymentMachineAvailable\n      isPrescriptionServiceAvailable\n      isQualificationSystemAvailable\n    }\n  }\n": types.SimulatorStatusDocument,
    "\n  mutation SetSimulatedPrescriptionService($isAvailable: Boolean!) {\n    setSimulatedPrescriptionService(isAvailable: $isAvailable)\n  }\n": types.SetSimulatedPrescriptionServiceDocument,
    "\n  mutation SetSimulatedClaimRejection($reason: String) {\n    setSimulatedClaimRejection(reason: $reason) {\n      claimRejection\n    }\n  }\n": types.SetSimulatedClaimRejectionDocument,
    "\n  query AcceptedClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n        fileName\n        status\n        receiptCount\n      }\n    }\n  }\n": types.AcceptedClaimFilesDocument,
    "\n  mutation ReturnSimulatedReceipts($claimFileId: Long!, $claims: [SimulatedReturnInput!]!) {\n    returnSimulatedReceipts(claimFileId: $claimFileId, claims: $claims) {\n      fileName\n    }\n  }\n": types.ReturnSimulatedReceiptsDocument,
    "\n  mutation IssueSimulatedNotice(\n    $claimFileId: Long!\n    $kind: ReviewNoticeKind!\n    $changes: [SimulatedReviewInput!]!\n    $paidAmount: Decimal\n  ) {\n    issueSimulatedNotice(claimFileId: $claimFileId, kind: $kind, changes: $changes, paidAmount: $paidAmount) {\n      fileName\n    }\n  }\n": types.IssueSimulatedNoticeDocument,
    "\n  mutation PlanHospitalization($patientId: Long!, $input: HospitalizationInput!) {\n    planHospitalization(patientId: $patientId, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": types.PlanHospitalizationDocument,
    "\n  mutation UpdateHospitalization($id: Long!, $input: HospitalizationInput!) {\n    updateHospitalization(id: $id, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n": types.UpdateHospitalizationDocument,
    "\n  query OtherStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n    }\n  }\n": types.OtherStaysDocument,
    "\n  query BedChoices($on: Date!) {\n    availableWards(on: $on) {\n      ward {\n        id\n        name\n      }\n      rooms {\n        id\n        name\n        bedCount\n        roomCharge\n      }\n    }\n    wardStatus(date: $on) {\n      wards {\n        rooms {\n          room {\n            id\n            bedCount\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n          }\n        }\n      }\n    }\n  }\n": types.BedChoicesDocument,
    "\n  mutation AssessNursingNeed($id: Long!, $date: Date!, $input: NursingNeedBInput!) {\n    assessNursingNeed(hospitalizationId: $id, date: $date, input: $input) {\n      state\n    }\n  }\n": types.AssessNursingNeedDocument,
    "\n  mutation ExcludeFromNursingNeed($id: Long!, $date: Date!, $reason: NursingNeedAssessmentExcludedReason!) {\n    excludeFromNursingNeed(hospitalizationId: $id, date: $date, reason: $reason) {\n      state\n    }\n  }\n": types.ExcludeFromNursingNeedDocument,
    "\n  query NursingNeeds($wardId: Long!, $date: Date!, $monthStart: Date!) {\n    nursingNeeds(wardId: $wardId, date: $date) {\n      hospitalizationId\n      dayNumber\n      isAssessmentDay\n      isAlwaysExcluded\n      state\n      excludedReason\n      aPoints\n      bPoints\n      cPoints\n      items\n      bDetail\n      bAssessedOn\n      meetsStandard\n      patient {\n        patientNumber\n        name\n      }\n    }\n    nursingNeedSummary(wardId: $wardId, from: $monthStart, to: $date) {\n      nursingNeedType\n      matchingDays\n      assessedDays\n      ratio\n      ambulanceCoefficient\n      index\n      unassessedDays\n    }\n  }\n": types.NursingNeedsDocument,
    "\n  mutation PrintPatientLabel($kind: BarcodeLabelKind!, $patientId: Long!) {\n    printLabels(kind: $kind, patientId: $patientId) {\n      kind\n      label {\n        code\n      }\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n      stay {\n        ward {\n          name\n        }\n        room {\n          name\n          bedCount\n        }\n        location {\n          bedPosition\n        }\n        department {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n": types.PrintPatientLabelDocument,
    "\n  mutation SaveWardPlan($wardId: Long!, $version: Int!, $input: WardPlanInput!) {\n    saveWardPlan(wardId: $wardId, version: $version, input: $input) {\n      version\n    }\n  }\n": types.SaveWardPlanDocument,
    "\n  mutation DeleteWardPlan($wardId: Long!, $version: Int!) {\n    deleteWardPlan(wardId: $wardId, version: $version)\n  }\n": types.DeleteWardPlanDocument,
    "\n  query WardPlan($wardId: Long!, $on: Date!) {\n    wardPlan(wardId: $wardId, on: $on) {\n      columns\n      rows\n      version\n      items {\n        kind\n        roomId\n        label\n        x\n        y\n        width\n        height\n      }\n    }\n  }\n": types.WardPlanDocument,
    "\n  query RoomConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      state\n      consent {\n        roomId\n      }\n    }\n  }\n": types.RoomConsentsDocument,
    "\n  mutation UpdateRoomMemo($roomId: Long!, $memo: String) {\n    updateRoomMemo(roomId: $roomId, memo: $memo) {\n      id\n    }\n  }\n": types.UpdateRoomMemoDocument,
    "\n  mutation PlanTransfer($id: Long!, $input: TransferInput!) {\n    planTransfer(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n": types.PlanTransferDocument,
    "\n  mutation PlanDepartmentChange($id: Long!, $input: DepartmentChangeInput!) {\n    planDepartmentChange(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n": types.PlanDepartmentChangeDocument,
    "\n  mutation PlanDischarge($id: Long!, $plannedOn: Date!, $plannedAt: DateTime) {\n    planDischarge(hospitalizationId: $id, plannedOn: $plannedOn, plannedAt: $plannedAt) {\n      dayNumber\n    }\n  }\n": types.PlanDischargeDocument,
    "\n  mutation CompleteAdmission($id: Long!, $admittedAt: DateTime) {\n    completeAdmission(id: $id, admittedAt: $admittedAt) {\n      dayNumber\n    }\n  }\n": types.CompleteAdmissionDocument,
    "\n  mutation CompleteDischarge($id: Long!, $dischargedAt: DateTime, $destination: String!) {\n    completeDischarge(hospitalizationId: $id, dischargedAt: $dischargedAt, dischargeDestination: $destination) {\n      dayNumber\n    }\n  }\n": types.CompleteDischargeDocument,
    "\n  mutation RegisterOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    registerOutsideVisit(hospitalizationId: $id, input: $input) {\n      explanation\n    }\n  }\n": types.RegisterOutsideVisitDocument,
    "\n  mutation UpdateOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    updateOutsideVisit(id: $id, input: $input) {\n      explanation\n    }\n  }\n": types.UpdateOutsideVisitDocument,
    "\n  mutation RemoveOutsideVisit($id: Long!) {\n    removeOutsideVisit(id: $id)\n  }\n": types.RemoveOutsideVisitDocument,
    "\n  query PrepareOutsideVisit($id: Long!, $visitedOn: Date!, $claim: OutsideClaimInput!) {\n    prepareOutsideVisit(hospitalizationId: $id, visitedOn: $visitedOn, claim: $claim) {\n      deductionPercent\n      settlement\n      ward {\n        isDpc\n      }\n      referralLetters {\n        id\n        title\n        storageKey\n      }\n    }\n  }\n": types.PrepareOutsideVisitDocument,
    "\n  mutation CancelHospitalization($id: Long!) {\n    cancelHospitalization(id: $id)\n  }\n": types.CancelHospitalizationDocument,
    "\n  mutation CancelDischarge($id: Long!) {\n    cancelDischarge(hospitalizationId: $id) {\n      dayNumber\n    }\n  }\n": types.CancelDischargeDocument,
    "\n  mutation CompleteTransfer($id: Long!, $actual: TransferInput) {\n    completeTransfer(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n": types.CompleteTransferDocument,
    "\n  mutation CancelTransfer($id: Long!) {\n    cancelTransfer(id: $id)\n  }\n": types.CancelTransferDocument,
    "\n  mutation CompleteDepartmentChange($id: Long!, $actual: DepartmentChangeInput) {\n    completeDepartmentChange(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n": types.CompleteDepartmentChangeDocument,
    "\n  mutation CancelDepartmentChange($id: Long!) {\n    cancelDepartmentChange(id: $id)\n  }\n": types.CancelDepartmentChangeDocument,
    "\n  query Stay($id: Long!) {\n    hospitalization(id: $id) {\n      dayNumber\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        dischargedAt\n        feeStartDate\n        dischargeDestination\n        admissionSource\n        admissionSourceName\n        isEmergency\n        isCommunityCareTarget\n        isOver90DaysExempt\n        over90DaysReason\n      }\n      patient {\n        id\n        patientNumber\n        name\n        birthDate\n        sex\n      }\n      location {\n        bedPosition\n      }\n      ward {\n        id\n        name\n      }\n      room {\n        id\n        name\n        bedCount\n      }\n      department {\n        id\n        name\n      }\n      doctor {\n        id\n        name\n      }\n    }\n    movementHistory(hospitalizationId: $id) {\n      locations {\n        id\n        isCompleted\n        movedAt\n        wardId\n        roomId\n        bedPosition\n      }\n      departments {\n        id\n        isCompleted\n        startDate\n        departmentId\n        doctorId\n      }\n    }\n    outsideVisits(hospitalizationId: $id) {\n      explanation\n      outsideVisit {\n        id\n        visitedOn\n        institutionName\n        institutionCode\n        departmentName\n        reason\n        deductionPercent\n        settlement\n        claim {\n          includesBundledServices\n          includesExpensiveScan\n          isSettledByAgreement\n        }\n      }\n    }\n  }\n": types.StayDocument,
    "\n  query WardTasks($wardId: Long!, $date: Date!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      isOverdue\n      performerName\n      roomName\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n      record {\n        ...AdministrationFields\n      }\n    }\n  }\n": types.WardTasksDocument,
    "\n  query PatientByWristband($code: String!) {\n    patientByWristband(code: $code) {\n      patient {\n        id\n        name\n      }\n    }\n  }\n": types.PatientByWristbandDocument,
    "\n  query DischargedPatients($wardId: Long) {\n    patientList(category: \"退院済み\", wardId: $wardId, limit: 100) {\n      hospitalization {\n        hospitalization {\n          id\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n      }\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n        }\n      }\n    }\n  }\n": types.DischargedPatientsDocument,
    "\n  query WardOverview($date: Date!) {\n    wardOverview(date: $date) {\n      bedCount\n      occupiedBeds\n      occupancyRate\n      wards {\n        bedCount\n        occupiedBeds\n        ward {\n          id\n          name\n          wardType\n        }\n      }\n    }\n  }\n": types.WardOverviewDocument,
    "\n  fragment WardMovementFields on WardMovement {\n    kind\n    hospitalizationId\n    plannedOn\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n    }\n    fromWard {\n      name\n    }\n    fromRoom {\n      name\n    }\n    toWard {\n      name\n    }\n    toRoom {\n      id\n      name\n    }\n  }\n": types.WardMovementFieldsFragmentDoc,
    "\n  query WardStatus($date: Date!, $wardId: Long) {\n    wardStatus(date: $date, wardId: $wardId) {\n      unassigned {\n        ...WardMovementFields\n      }\n      arrivals {\n        ...WardMovementFields\n      }\n      departures {\n        ...WardMovementFields\n      }\n      wards {\n        occupancy {\n          ward {\n            id\n            name\n          }\n        }\n        rooms {\n          occupiedBeds\n          sex\n          room {\n            id\n            name\n            wardId\n            bedCount\n            roomCharge\n            memo\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n            dayNumber\n            plannedDischargeOn\n            daysUntilDischarge\n            patient {\n              id\n              patientNumber\n              name\n              kana\n              birthDate\n              sex\n            }\n            alerts {\n              ...PatientAlerts\n            }\n            department {\n              name\n            }\n            doctor {\n              id\n              name\n            }\n          }\n        }\n      }\n    }\n  }\n": types.WardStatusDocument,
    "\n  query WardWork($wardId: Long!, $date: Date!, $needsAssessment: Boolean!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      rp {\n        usageName\n      }\n    }\n    nursingNeeds(wardId: $wardId, date: $date) @include(if: $needsAssessment) {\n      state\n    }\n  }\n": types.WardWorkDocument,
    "\n  query VitalsCategory {\n    measurementCategories {\n      category {\n        id\n        name\n        isStandard\n      }\n    }\n  }\n": types.VitalsCategoryDocument,
    "\n  query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {\n    wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      items {\n        isVisible\n        item {\n          id\n          name\n          unit\n          inputType\n          decimalPlaces\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n": types.WardMeasurementSheetsDocument,
    "\n  mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {\n    saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {\n      recordedBy\n    }\n  }\n": types.SaveWardMeasurementsDocument,
    "\n  query Doctors {\n    staffMembers {\n      staff {\n        id\n        name\n        role\n        joinedOn\n        retiredOn\n      }\n    }\n  }\n": types.DoctorsDocument,
    "\n  query Wards {\n    hospitalSettings {\n      wards {\n        ward {\n          id\n          name\n          validTo\n          isDpc\n        }\n        rooms {\n          id\n          name\n          bedCount\n          validTo\n        }\n      }\n    }\n  }\n": types.WardsDocument,
    "\n  query VisitPurposes($on: Date) {\n    visitPurposes(on: $on) {\n      id\n      name\n    }\n  }\n": types.VisitPurposesDocument,
    "\n  query Departments($on: Date) {\n    departments(on: $on) {\n      id\n      name\n    }\n  }\n": types.DepartmentsDocument,
    "\n  query Me {\n    home {\n      permissions\n      medicalInstitution {\n        name\n        hintStartedOn\n      }\n      staff {\n        id\n        name\n        role\n        occupation\n        hpkiVerifiedAt\n      }\n    }\n  }\n": types.MeDocument,
    "\n  query StaffNames {\n    staffMembers {\n      staff {\n        id\n        name\n      }\n    }\n  }\n": types.StaffNamesDocument,
};

/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartGuideAi {\n    startGuideAi\n  }\n"): typeof import('./graphql').StartGuideAiDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation VerifyDemoPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n"): typeof import('./graphql').VerifyDemoPerformerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Logout($refreshToken: String!) {\n    logout(refreshToken: $refreshToken)\n  }\n"): typeof import('./graphql').LogoutDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RefreshLogin($refreshToken: String!) {\n    refreshLogin(refreshToken: $refreshToken) {\n      accessToken\n    }\n  }\n"): typeof import('./graphql').RefreshLoginDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Home {\n    home {\n      staff {\n        id\n        name\n        role\n        occupation\n      }\n      medicalInstitution {\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').HomeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Login($email: String!, $password: String!, $otp: String!) {\n    login(email: $email, password: $password, otp: $otp) {\n      accessToken\n      refreshToken\n      medicalInstitutions {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').LoginDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientBand($patientId: Long!, $today: Date!) {\n    patient(id: $patientId) {\n      age\n      hasSameName\n      alerts {\n        ...PatientAlerts\n      }\n      patient {\n        ...PatientBasics\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n      }\n    }\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').PatientBandDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterTrafficAccident(\n    $patientId: Long!\n    $input: TrafficAccidentInput!\n    $accidentInsuranceId: Long\n    $acceptsSameDate: Boolean\n  ) {\n    registerTrafficAccident(\n      patientId: $patientId\n      input: $input\n      accidentInsuranceId: $accidentInsuranceId\n      acceptsSameDate: $acceptsSameDate\n    ) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterTrafficAccidentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeTrafficAccident($id: Long!, $input: TrafficAccidentInput!) {\n    changeTrafficAccident(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ChangeTrafficAccidentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AutoInsurers {\n    autoInsurers {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').AutoInsurersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAutoInsurer($input: AutoInsurerInput!) {\n    registerAutoInsurer(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterAutoInsurerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddAccidentInsurer($accidentId: Long!, $input: AccidentInsurerInput!) {\n    addAccidentInsurer(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').AddAccidentInsurerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeAccidentInsurer($id: Long!, $input: AccidentInsurerInput!) {\n    changeAccidentInsurer(id: $id, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ChangeAccidentInsurerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterDisclosureConsent($accidentId: Long!, $input: DisclosureConsentInput!) {\n    registerDisclosureConsent(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterDisclosureConsentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordInsurerContact($accidentId: Long!, $input: InsurerContactInput!) {\n    recordInsurerContact(accidentId: $accidentId, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RecordInsurerContactDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query TrafficAccidentList {\n    trafficAccidentList(limit: 500) {\n      hasMore\n      accidents {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n        }\n        accident {\n          id\n          accidentDate\n          status\n        }\n        route {\n          insurerName\n          route {\n            method\n          }\n        }\n        tasks {\n          kind\n          message\n          days\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').TrafficAccidentListDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CertificateFields on AccidentCertificateView {\n    doctorName\n    certificate {\n      id\n      version\n      status\n      doctorId\n      periodStart\n      periodEnd\n      treatmentStartedOn\n      inpatientFrom\n      inpatientTo\n      inpatientDays\n      outpatientFrom\n      outpatientTo\n      outpatientActualDays\n      course\n      findings\n      initialConsciousness\n      preExisting\n      fixationKind\n      fixationFrom\n      fixationTo\n      attendantReason\n      attendantFrom\n      attendantTo\n      residualDisability\n      outcome\n      healedOn\n      confirmedAt\n    }\n    diseases {\n      patientDiseaseId\n      displayName\n      startedOn\n    }\n  }\n"): typeof import('./graphql').CertificateFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment FindingFields on ResidualDisabilityFinding {\n    kind\n    site\n    movement\n    passiveRight\n    passiveLeft\n    activeRight\n    activeLeft\n    description\n  }\n"): typeof import('./graphql').FindingFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ResidualCertificateFields on ResidualCertificateView {\n    doctorName\n    needsRevision\n    certificate {\n      id\n      version\n      status\n      symptomFixedOn\n      occupation\n      diseaseNames\n      inpatientDays\n      outpatientActualDays\n      preExisting\n      subjectiveSymptoms\n      objectiveFindings\n      prospect\n      confirmedAt\n      handedOn\n      handedTo\n    }\n    findings {\n      ...FindingFields\n    }\n  }\n"): typeof import('./graphql').ResidualCertificateFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment TrafficAccidentFields on TrafficAccidentView {\n    calculatedTotal\n    notices\n    accident {\n      id\n      patientId\n      status\n      accidentDate\n      accidentTime\n      firstVisitOn\n      workRelation\n      situation\n      counterpart\n      policeReport\n      place\n      injuredSite\n      previousInstitution\n      previousFirstVisitOn\n      memo\n      endedOn\n      endedBy\n      endChangedReason\n    }\n    routes {\n      insuranceName\n      insurerName\n      explainedByName\n      route {\n        id\n        method\n        startDate\n        endDate\n        endReason\n        endNote\n        correctionNote\n        coveredRange\n        explainedOn\n        illnessReportStatus\n        illnessReportOn\n        copaymentPayer\n        trafficAccidentInsurerId\n      }\n    }\n    insurers {\n      accidentInsurer {\n        id\n        autoInsurerId\n        role\n        claimNumber\n        policyNumber\n        contactPerson\n        contactPhone\n      }\n      autoInsurer {\n        name\n      }\n    }\n    consents {\n      insurerName\n      documents\n      consent {\n        id\n        trafficAccidentInsurerId\n        consentedOn\n        signer\n        revokedOn\n      }\n    }\n    contacts {\n      insurerName\n      staffName\n      contact {\n        id\n        contactedAt\n        direction\n        kind\n        content\n      }\n    }\n    certificates {\n      ...CertificateFields\n    }\n    residualCertificates {\n      ...ResidualCertificateFields\n    }\n    deadlines {\n      kind\n      lastDay\n      daysLeft\n    }\n  }\n"): typeof import('./graphql').TrafficAccidentFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientTrafficAccidents($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      ...TrafficAccidentFields\n    }\n  }\n"): typeof import('./graphql').PatientTrafficAccidentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AmountFields on StatementAmounts {\n    technical\n    medicine\n    examination\n    other\n    total\n  }\n"): typeof import('./graphql').AmountFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AccidentMonthFields on AccidentMonth {\n    treatmentMonth\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    isOngoing\n    billedAmount\n    insurerName\n    revisedAmount\n    difference\n    amounts {\n      ...AmountFields\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    route {\n      id\n      method\n      startDate\n      endDate\n      patientTrafficAccidentId\n      copaymentPayer\n      trafficAccidentInsurerId\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      insurerPaidAmount\n      balance\n    }\n    statement {\n      ...StatementFields\n    }\n    collection {\n      paidAmount\n      remainingAmount\n      overpaidAmount\n      needsHandling\n      lateDays\n      delay\n      payments {\n        amount\n        isCanceled\n        payment {\n          id\n          paidOn\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').AccidentMonthFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment StatementFields on AccidentStatement {\n    id\n    version\n    status\n    purpose\n    scope\n    periodStart\n    periodEnd\n    actualDays\n    technicalPoints\n    medicinePoints\n    technicalUnitPrice\n    medicineUnitPrice\n    technicalRatePercent\n    examinationAmount\n    billedAmount\n    sentOn\n    dueOn\n    needsRevision\n    accidentPaymentRouteId\n    accidentCertificateId\n    trafficAccidentInsurerId\n    shortfallHandling\n    shortfallReason\n  }\n"): typeof import('./graphql').StatementFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentMonths($accidentId: Long!) {\n    accidentMonths(accidentId: $accidentId) {\n      ...AccidentMonthFields\n    }\n  }\n"): typeof import('./graphql').AccidentMonthsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientAccidentDates($patientId: Long!) {\n    patientTrafficAccidents(patientId: $patientId) {\n      accident {\n        id\n        accidentDate\n      }\n    }\n  }\n"): typeof import('./graphql').PatientAccidentDatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrepareAccidentCertificate($accidentId: Long!, $from: Date!, $to: Date!) {\n    prepareAccidentCertificate(accidentId: $accidentId, from: $from, to: $to) {\n      certificate {\n        id\n        status\n        doctorId\n        periodStart\n        periodEnd\n        treatmentStartedOn\n        inpatientDays\n        outpatientActualDays\n        course\n        findings\n        initialConsciousness\n        preExisting\n        fixationKind\n        fixationFrom\n        fixationTo\n        attendantReason\n        attendantFrom\n        attendantTo\n        residualDisability\n        outcome\n        healedOn\n      }\n      diseases {\n        patientDiseaseId\n      }\n      previous {\n        certificate {\n          periodStart\n          course\n        }\n      }\n      recorded {\n        inpatientDays\n        outpatientActualDays\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n"): typeof import('./graphql').PrepareAccidentCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveAccidentCertificate($accidentId: Long!, $id: Long, $input: AccidentCertificateInput!) {\n    saveAccidentCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SaveAccidentCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmAccidentCertificate($id: Long!) {\n    confirmAccidentCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmAccidentCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentCertificateDocument($id: Long!) {\n    accidentCertificate(id: $id) {\n      ...CertificateDocumentFields\n    }\n  }\n"): typeof import('./graphql').AccidentCertificateDocumentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CertificateDocumentFields on AccidentCertificateDocument {\n    patientName\n    patientBirthDate\n    patientAddress\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    certificate {\n      ...CertificateFields\n    }\n  }\n"): typeof import('./graphql').CertificateDocumentFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndAccidentTreatment(\n    $accidentId: Long!\n    $status: PatientTrafficAccidentStatus!\n    $on: Date!\n    $changedReason: String\n  ) {\n    endAccidentTreatment(accidentId: $accidentId, status: $status, on: $on, changedReason: $changedReason) {\n      notices\n    }\n  }\n"): typeof import('./graphql').EndAccidentTreatmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ResumeAccidentTreatment($accidentId: Long!, $reason: String!) {\n    resumeAccidentTreatment(accidentId: $accidentId, reason: $reason) {\n      notices\n    }\n  }\n"): typeof import('./graphql').ResumeAccidentTreatmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrepareResidualCertificate($accidentId: Long!) {\n    prepareResidualCertificate(accidentId: $accidentId) {\n      certificate {\n        id\n        status\n        occupation\n        diseaseNames\n        inpatientDays\n        outpatientActualDays\n        preExisting\n        subjectiveSymptoms\n        objectiveFindings\n        prospect\n        symptomFixedOn\n      }\n      findings {\n        ...FindingFields\n      }\n      accidentDate\n      recorded {\n        inpatientFrom\n        inpatientTo\n        outpatientFrom\n        outpatientTo\n      }\n    }\n  }\n"): typeof import('./graphql').PrepareResidualCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveResidualCertificate($accidentId: Long!, $id: Long, $input: ResidualCertificateInput!) {\n    saveResidualCertificate(accidentId: $accidentId, id: $id, input: $input) {\n      certificate {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SaveResidualCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmResidualCertificate($id: Long!) {\n    confirmResidualCertificate(id: $id) {\n      certificate {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmResidualCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordResidualHandover(\n    $id: Long!\n    $to: ResidualDisabilityCertificateHandedTo!\n    $on: Date!\n    $accidentInsurerId: Long\n  ) {\n    recordResidualCertificateHandover(id: $id, to: $to, on: $on, accidentInsurerId: $accidentInsurerId) {\n      certificate {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RecordResidualHandoverDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ResidualCertificateDocument($id: Long!) {\n    residualCertificate(id: $id) {\n      accidentDate\n      patientName\n      patientBirthDate\n      patientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      certificate {\n        ...ResidualCertificateFields\n      }\n    }\n  }\n"): typeof import('./graphql').ResidualCertificateDocumentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InsurerClaims {\n    insurerClaims {\n      isLate\n      claimNumber\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      accident {\n        id\n      }\n      insurer {\n        id\n        name\n      }\n      month {\n        ...AccidentMonthFields\n      }\n    }\n  }\n"): typeof import('./graphql').InsurerClaimsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmAccidentStatements($inputs: [AccidentStatementInput!]!) {\n    confirmAccidentStatements(inputs: $inputs) {\n      paymentRouteId\n      scope\n      periodStart\n      reasons\n    }\n  }\n"): typeof import('./graphql').ConfirmAccidentStatementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelInsurerPayment($id: Long!) {\n    cancelInsurerPayment(id: $id) {\n      payment {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').CancelInsurerPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordIllnessReport($routeId: Long!, $on: Date!) {\n    recordIllnessReport(routeId: $routeId, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RecordIllnessReportDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RevokeDisclosureConsent($id: Long!, $on: Date!) {\n    revokeDisclosureConsent(id: $id, on: $on) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RevokeDisclosureConsentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterInsurerPayment($input: InsurerPaymentInput!) {\n    registerInsurerPayment(input: $input) {\n      payment {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterInsurerPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SettleStatementDifference($id: Long!, $handling: AccidentStatementShortfallHandling!, $reason: String!) {\n    settleStatementDifference(id: $id, handling: $handling, reason: $reason) {\n      id\n    }\n  }\n"): typeof import('./graphql').SettleStatementDifferenceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DecidePaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    decidePaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').DecidePaymentRouteDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SwitchPaymentRoute(\n    $accidentId: Long!\n    $startDate: Date!\n    $input: PaymentRouteInput!\n    $reason: AccidentPaymentRouteEndReason!\n    $note: String\n  ) {\n    switchPaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input, reason: $reason, note: $note) {\n      accident {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SwitchPaymentRouteDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PreviewRouteSwitch($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {\n    previewRouteSwitch(accidentId: $accidentId, startDate: $startDate, input: $input) {\n      blockers\n      accountings {\n        date\n        paidAmount\n        isSettledInBatch\n      }\n      calendars {\n        calendar {\n          yearMonth\n          isLocked\n        }\n        dates\n        paidAmount\n      }\n      statements {\n        hasRest\n        statement {\n          id\n          periodStart\n          periodEnd\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PreviewRouteSwitchDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PreviewAccidentStatement($input: AccidentStatementInput!) {\n    previewAccidentStatement(input: $input) {\n      ...AccidentStatementViewFields\n    }\n  }\n"): typeof import('./graphql').PreviewAccidentStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentStatement($id: Long!) {\n    accidentStatement(id: $id) {\n      ...AccidentStatementViewFields\n    }\n  }\n"): typeof import('./graphql').AccidentStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmAccidentStatement($input: AccidentStatementInput!) {\n    confirmAccidentStatement(input: $input) {\n      statement {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmAccidentStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelAccidentStatement($id: Long!) {\n    cancelAccidentStatement(id: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').CancelAccidentStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordStatementSent($id: Long!, $on: Date!) {\n    recordStatementSent(id: $id, on: $on) {\n      id\n    }\n  }\n"): typeof import('./graphql').RecordStatementSentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeStatementDueDate($id: Long!, $on: Date!) {\n    changeStatementDueDate(id: $id, on: $on) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeStatementDueDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StatementCertificate($id: Long!, $accidentInsurerId: Long) {\n    accidentCertificate(id: $id, accidentInsurerId: $accidentInsurerId) {\n      ...CertificateDocumentFields\n    }\n  }\n"): typeof import('./graphql').StatementCertificateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AccidentStatementViewFields on AccidentStatementView {\n    amounts {\n      ...AmountFields\n    }\n    statement {\n      ...StatementFields\n      autoLiabilityStandardId\n    }\n    header {\n      recipientName\n      recipientDepartment\n      contactPerson\n      claimNumber\n      policyNumber\n      patientName\n      patientNumber\n      patientBirthDate\n      accidentDate\n      diseaseNames\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n    }\n    lines {\n      categoryCode\n      name\n      remark\n      statementColumn\n      points\n      amount\n      times\n    }\n    missing {\n      kind\n      message\n      assignee\n    }\n    patientPayment {\n      billedAmount\n      paidAmount\n      balance\n    }\n    feeInvoice {\n      ...InvoiceFields\n    }\n  }\n"): typeof import('./graphql').AccidentStatementViewFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InsurerMailings($ids: [Long!]!) {\n    insurerMailings(statementIds: $ids) {\n      recipientName\n      recipientDepartment\n      recipientPostalCode\n      recipientAddress\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      totalAmount\n      statements {\n        ...AccidentStatementViewFields\n      }\n      certificates {\n        ...CertificateDocumentFields\n      }\n    }\n  }\n"): typeof import('./graphql').InsurerMailingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AdministerManually($taskId: Long!, $input: ManualAdministrationInput!) {\n    administerManually(taskId: $taskId, input: $input) {\n      status\n    }\n  }\n"): typeof import('./graphql').AdministerManuallyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SkipTask($taskId: Long!, $reason: String!) {\n    skipTask(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n"): typeof import('./graphql').SkipTaskDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelAdministration($taskId: Long!, $reason: String!) {\n    cancelAdministration(taskId: $taskId, reason: $reason) {\n      status\n    }\n  }\n"): typeof import('./graphql').CancelAdministrationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AdministrationHistory($orderId: Long!) {\n    administrationHistory(orderId: $orderId) {\n      event\n      occurredAt\n      staffName\n      note\n      verifiedByBarcode\n      rpNumber\n      task {\n        ...TaskFields\n      }\n    }\n  }\n"): typeof import('./graphql').AdministrationHistoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment TaskFields on Task {\n    id\n    orderId\n    scheduledDate\n    scheduledTime\n    timing\n  }\n"): typeof import('./graphql').TaskFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AdministrationFields on AdministrationRecord {\n    performedAt\n    verifiedByBarcode\n    comment\n  }\n"): typeof import('./graphql').AdministrationFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PrintCode($kind: BarcodeLabelKind!, $patientId: Long!, $date: Date!, $taskIds: [Long!]) {\n    printLabels(kind: $kind, patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        code\n      }\n    }\n  }\n"): typeof import('./graphql').PrintCodeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PerformerVerification {\n    home {\n      staff {\n        performerVerifiedAt\n      }\n    }\n  }\n"): typeof import('./graphql').PerformerVerificationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation VerifyPerformer($password: String!) {\n    verifyPerformer(password: $password)\n  }\n"): typeof import('./graphql').VerifyPerformerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {\n    verifyAdministration(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n"): typeof import('./graphql').VerifyAdministrationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {\n    administer(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {\n      status\n    }\n  }\n"): typeof import('./graphql').AdministerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AiRemaining {\n    aiRemaining {\n      function\n      remaining\n    }\n  }\n"): typeof import('./graphql').AiRemainingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AccidentChargeFields on AccidentCharge {\n    method\n    payer\n    copayment\n    amounts {\n      technical\n      medicine\n      examination\n      other\n      total\n    }\n  }\n"): typeof import('./graphql').AccidentChargeFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentFeeItemsOn($on: Date!) {\n    accidentFeeItems(on: $on) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n    }\n  }\n"): typeof import('./graphql').AccidentFeeItemsOnDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccountingSets($patientId: Long!, $on: Date!) {\n    orderSets(kind: \"会計\", patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        name\n        accountingScope\n      }\n      items {\n        displayName\n      }\n    }\n  }\n"): typeof import('./graphql').AccountingSetsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccountingItemsOfSet($id: Long!, $on: Date!) {\n    accountingItemsOfSet(orderSetId: $id, on: $on) {\n      procedureCode\n      medicineCode\n      equipmentCode\n      nonInsuredServiceId\n      quantity\n    }\n  }\n"): typeof import('./graphql').AccountingItemsOfSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ItemFields on CalculationItemView {\n    code\n    name\n    feeAmount\n    isExcluded\n    item {\n      id\n      quantity\n      commentMasterId\n      commentValue\n      medicalProcedureMasterId\n      bundledBy\n      ratePercent\n      specialCharge\n      origin\n      mealFeeId\n      accidentFeeItemId\n      statementColumn\n      isColumnManual\n    }\n  }\n"): typeof import('./graphql').ItemFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment UnitFields on CalculationUnitView {\n    insuranceName\n    isCommentOnly\n    orderId\n    totalPoints\n    unit {\n      id\n      categoryCode\n      claimType\n      insuranceCombinationId\n      departmentId\n      isAutoCalculated\n      accidentSite\n      points\n      feeAmount\n      times\n    }\n    items {\n      ...ItemFields\n    }\n  }\n"): typeof import('./graphql').UnitFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ProblemFields on AccountingProblemReport {\n    id\n    severity\n    message\n    isDismissed\n    serviceDate\n    hintKey\n  }\n"): typeof import('./graphql').ProblemFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment InvoiceFields on InvoiceView {\n    amount\n    paidAmount\n    insurerPaidAmount\n    balance\n    balanceKind\n    invoice {\n      id\n      patientId\n      status\n      issuedOn\n      excludedFromCollection\n      sessionAccountingId\n      costCalendarId\n      accidentStatementId\n      overriddenAmount\n      overriddenMealAmount\n      discountAmount\n    }\n  }\n"): typeof import('./graphql').InvoiceFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RevisionFields on AccountingRevisionView {\n    staffName\n    revision {\n      id\n      editedAt\n      trigger\n      pointDifference\n    }\n  }\n"): typeof import('./graphql').RevisionFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BillingCombinations($patientId: Long!, $on: Date) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n      patientHealthInsuranceId\n      patientAccidentInsuranceId\n      patientTrafficAccidentId\n    }\n  }\n"): typeof import('./graphql').BillingCombinationsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InvoiceBatch($id: Long!) {\n    invoiceBatch(id: $id) {\n      succeeded\n      failed\n      remaining\n      batch {\n        id\n        kind\n        status\n      }\n      lines {\n        item {\n          id\n          result\n          errorMessage\n        }\n        patient {\n          name\n        }\n        yearMonth\n      }\n    }\n  }\n"): typeof import('./graphql').InvoiceBatchDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StopInvoiceBatch($id: Long!) {\n    stopInvoiceBatch(id: $id) {\n      remaining\n    }\n  }\n"): typeof import('./graphql').StopInvoiceBatchDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ConsentChoices($patientId: Long!, $on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      priceWithTax\n      selectiveKind\n      needsConsent\n    }\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        name\n      }\n      room {\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').ConsentChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UninsuredChargeCheck($input: UninsuredExplanationInput!) {\n    uninsuredChargeCheck(input: $input) {\n      service {\n        id\n        name\n      }\n      canCollect\n      reasons\n      explanation\n    }\n  }\n"): typeof import('./graphql').UninsuredChargeCheckDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ExplainUninsuredCharges($input: UninsuredExplanationInput!) {\n    explainUninsuredCharges(input: $input) {\n      state\n    }\n  }\n"): typeof import('./graphql').ExplainUninsuredChargesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UninsuredConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      serviceName\n      roomName\n      explainedByName\n      state\n      consent {\n        id\n        amount\n        explainedAt\n        consentedOn\n        revokedOn\n        notCollectedReason\n      }\n    }\n  }\n"): typeof import('./graphql').UninsuredConsentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UninsuredConsentForm($ids: [Long!]!) {\n    uninsuredConsentForm(ids: $ids)\n  }\n"): typeof import('./graphql').UninsuredConsentFormDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordUninsuredConsent($ids: [Long!]!, $fileId: Long!, $consentedOn: Date) {\n    recordUninsuredConsent(ids: $ids, patientFileId: $fileId, consentedOn: $consentedOn) {\n      state\n    }\n  }\n"): typeof import('./graphql').RecordUninsuredConsentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeclineUninsuredConsent($ids: [Long!]!, $reason: String!) {\n    declineUninsuredConsent(ids: $ids, reason: $reason) {\n      state\n    }\n  }\n"): typeof import('./graphql').DeclineUninsuredConsentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RevokeUninsuredConsent($id: Long!, $revokedOn: Date) {\n    revokeUninsuredConsent(id: $id, revokedOn: $revokedOn) {\n      state\n    }\n  }\n"): typeof import('./graphql').RevokeUninsuredConsentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment DocumentHeader on DocumentHeader {\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    visitedOn\n    doctorName\n  }\n"): typeof import('./graphql').DocumentHeaderFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PrivateLines on PrivateLine {\n    name\n    amount\n    taxAmount\n  }\n"): typeof import('./graphql').PrivateLinesFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment MedicineLines on MedicineDocument {\n    header {\n      ...DocumentHeader\n    }\n    medicines {\n      name\n      dose\n      usage\n      amount\n      comment\n    }\n  }\n"): typeof import('./graphql').MedicineLinesFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OutpatientDocuments($sessionId: Long!, $kinds: [OutpatientDocumentKind!]) {\n    outpatientDocuments(sessionId: $sessionId, kinds: $kinds) {\n      receipt {\n        header {\n          ...DocumentHeader\n        }\n        issuedOn\n        charges {\n          insuranceName\n          points\n          burdenRate\n          amount\n          yenPerPoint\n          accident {\n            __typename\n          }\n        }\n        sections {\n          section\n          points\n        }\n        totalPoints\n        insuranceAmount\n        privateLines {\n          ...PrivateLines\n        }\n        discountAmount\n        totalAmount\n        paidAmount\n        balance\n        balanceKind\n        paidAt\n      }\n      statement {\n        header {\n          ...DocumentHeader\n        }\n        lines {\n          section\n          names\n          points\n          times\n        }\n        totalPoints\n        privateLines {\n          ...PrivateLines\n        }\n        insuranceAmount\n      }\n      prescriptions {\n        ...PrescriptionSheet\n      }\n      medicineInformation {\n        ...MedicineLines\n      }\n      medicineNotebook {\n        ...MedicineLines\n      }\n    }\n  }\n"): typeof import('./graphql').OutpatientDocumentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment InpatientDocument on InpatientInvoiceDocument {\n    invoiceId\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientNumber\n    patientName\n    departmentName\n    yearMonth\n    from\n    to\n    issuedOn\n    charges {\n      insuranceName\n      points\n      burdenRate\n      insuranceAmount\n      yenPerPoint\n      accident {\n        __typename\n      }\n    }\n    sections {\n      section\n      points\n    }\n    totalPoints\n    insuranceAmount\n    mealAmount\n    privateLines {\n      ...PrivateLines\n    }\n    discountAmount\n    totalAmount\n  }\n"): typeof import('./graphql').InpatientDocumentFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InpatientReceipt($paymentId: Long!) {\n    inpatientReceipt(paymentId: $paymentId) {\n      invoice {\n        ...InpatientDocument\n      }\n      methodName\n      paidAt\n      receivedAmount\n      paidAmount\n      balance\n      balanceKind\n    }\n  }\n"): typeof import('./graphql').InpatientReceiptDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentReceipt($paymentId: Long!) {\n    accidentInvoiceReceipt(paymentId: $paymentId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      issuedOn\n      periodStart\n      periodEnd\n      lines {\n        name\n        amount\n      }\n      discountAmount\n      totalAmount\n      receivedAmount\n      methodName\n      paidAt\n      balance\n      balanceKind\n    }\n  }\n"): typeof import('./graphql').AccidentReceiptDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SettlementReceipt($id: Long!) {\n    settlementReceipt(id: $id) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      patientName\n      methodName\n      settlement {\n        totalAmount\n        settledAt\n        periodFrom\n        periodTo\n      }\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          amount\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').SettlementReceiptDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExportInvoiceBalances($scope: CollectionScope!, $from: Date!, $to: Date!) {\n    exportInvoiceBalances(scope: $scope, from: $from, to: $to)\n  }\n"): typeof import('./graphql').ExportInvoiceBalancesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InpatientCollections($yearMonth: String!) {\n    inpatientCollections(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n        hospitalizationId\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').InpatientCollectionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartPaymentBatch($invoiceIds: [Long!]!, $paymentMethodId: Long) {\n    startInpatientPaymentBatch(invoiceIds: $invoiceIds, paymentMethodId: $paymentMethodId) {\n      batch {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').StartPaymentBatchDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PendingMachinePayments {\n    pendingMachinePayments {\n      sentAmount\n      sentAt\n      paidAmount\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').PendingMachinePaymentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation HandleOrderCost($accountingId: Long!, $orderId: Long!, $resolution: CostSyncConflictResolution!) {\n    handleOrderCost(sessionAccountingId: $accountingId, orderId: $orderId, resolution: $resolution) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').HandleOrderCostDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OutpatientBillings($from: Date!, $to: Date!) {\n    outpatientBillings(from: $from, to: $to) {\n      state\n      redProblems\n      accounting {\n        id\n      }\n      session {\n        id\n        scheduledAt\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').OutpatientBillingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InvoiceSessions($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      invoice {\n        invoice {\n          id\n        }\n      }\n      session {\n        id\n        scheduledAt\n      }\n    }\n  }\n"): typeof import('./graphql').InvoiceSessionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SessionAccounting($sessionId: Long!) {\n    sessionAccounting(sessionId: $sessionId) {\n      canConfirm\n      totalPoints\n      insuranceAmount\n      privateAmount\n      patientAmount\n      accounting {\n        id\n        status\n        visitKind\n      }\n      session {\n        id\n        status\n        scheduledAt\n        doctorId\n        patientId\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        points\n        amount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      specialCharges {\n        kind\n        medicineNames\n        total\n      }\n      units {\n        ...UnitFields\n      }\n      unimportedOrders {\n        orderId\n        kind\n        reason\n        isOtherDepartment\n      }\n      conflicts {\n        orderId\n        kind\n        isCanceled\n        conflict {\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n    outpatientRecord(sessionId: $sessionId) {\n      record {\n        id\n        content\n      }\n    }\n  }\n"): typeof import('./graphql').SessionAccountingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccountingRevisions($accountingId: Long!) {\n    accountingRevisions(sessionAccountingId: $accountingId) {\n      ...RevisionFields\n    }\n  }\n"): typeof import('./graphql').AccountingRevisionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation OpenSessionAccounting($sessionId: Long!) {\n    openSessionAccounting(sessionId: $sessionId) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').OpenSessionAccountingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddCalculationUnit($accountingId: Long!, $input: CalculationUnitInput!) {\n    addCalculationUnit(sessionAccountingId: $accountingId, input: $input) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').AddCalculationUnitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateCalculationUnit($id: Long!, $input: CalculationUnitChangeInput!) {\n    updateCalculationUnit(calculationUnitId: $id, input: $input) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').UpdateCalculationUnitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateCalculationItem($id: Long!, $quantity: Decimal, $commentValue: String, $removesRate: Boolean) {\n    updateCalculationItem(\n      calculationItemId: $id\n      quantity: $quantity\n      commentValue: $commentValue\n      removesRate: $removesRate\n    ) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').UpdateCalculationItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveCalculationItems($ids: [Long!]!) {\n    removeCalculationItems(calculationItemIds: $ids) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').RemoveCalculationItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeVisitKind($accountingId: Long!, $visitKind: SessionAccountingVisitKind!) {\n    changeVisitKind(sessionAccountingId: $accountingId, visitKind: $visitKind) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').ChangeVisitKindDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReimportSessionAccounting($accountingId: Long!) {\n    reimportSessionAccounting(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').ReimportSessionAccountingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmSessionAccounting($accountingId: Long!, $overriddenAmount: Decimal, $usesCalculatedAmount: Boolean) {\n    confirmSessionAccounting(\n      sessionAccountingId: $accountingId\n      overriddenAmount: $overriddenAmount\n      usesCalculatedAmount: $usesCalculatedAmount\n    ) {\n      difference\n      sessionAccounting {\n        invoice {\n          invoice {\n            id\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmSessionAccountingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelAccountingConfirmation($accountingId: Long!) {\n    cancelAccountingConfirmation(sessionAccountingId: $accountingId) {\n      canConfirm\n    }\n  }\n"): typeof import('./graphql').CancelAccountingConfirmationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BillingVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientAccountings(patientId: $patientId, after: $after) {\n      hasMore\n      accountings {\n        session {\n          id\n          scheduledAt\n          status\n          visitPurposeId\n        }\n        totalPoints\n        accounting {\n          status\n        }\n        invoice {\n          ...InvoiceFields\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').BillingVisitsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BillingStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n      }\n    }\n  }\n"): typeof import('./graphql').BillingStaysDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StayMonths($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n  }\n"): typeof import('./graphql').StayMonthsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientInvoices($patientId: Long!) {\n    patientInvoices(patientId: $patientId) {\n      calendar {\n        id\n      }\n      accidentStatement {\n        id\n        periodStart\n        periodEnd\n        scope\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').PatientInvoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InvoicePayments($invoiceId: Long!) {\n    invoicePayments(invoiceId: $invoiceId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      invoice {\n        ...InvoiceFields\n        specialCharges {\n          id\n          kind\n          amount\n          taxAmount\n        }\n      }\n      insuranceAmount\n      mealAmount\n      privateAmount\n      allocation {\n        insuranceUnpaid\n        privateUnpaid\n      }\n      payments {\n        methodName\n        receiverName\n        isCanceled\n        payment {\n          id\n          amount\n          paidAt\n          paymentMethodId\n          batchSettlementId\n          canceledPaymentId\n          receivedBy\n        }\n      }\n      pastUnpaid\n      pastOverpaid\n      defaultPaymentMethodId\n    }\n  }\n"): typeof import('./graphql').InvoicePaymentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPayment($invoiceId: Long!, $input: PaymentInput!) {\n    registerPayment(invoiceId: $invoiceId, input: $input) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').RegisterPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdatePayment($id: Long!, $input: PaymentInput!) {\n    updatePayment(paymentId: $id, input: $input) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').UpdatePaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelPayment($id: Long!) {\n    cancelPayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').CancelPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeletePayment($id: Long!) {\n    deletePayment(paymentId: $id) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').DeletePaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetInvoiceDiscount($invoiceId: Long!, $amount: Decimal!) {\n    setInvoiceDiscount(invoiceId: $invoiceId, amount: $amount) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').SetInvoiceDiscountDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SendToPaymentMachine($invoiceId: Long!) {\n    sendToPaymentMachine(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').SendToPaymentMachineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PayAtSimulatedMachine($invoiceId: Long!) {\n    payAtSimulatedMachine(invoiceId: $invoiceId)\n  }\n"): typeof import('./graphql').PayAtSimulatedMachineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReceivePaymentMachineResult($invoiceId: Long!) {\n    receivePaymentMachineResult(invoiceId: $invoiceId) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').ReceivePaymentMachineResultDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetInvoiceExcluded($invoiceId: Long!, $isExcluded: Boolean!) {\n    setInvoiceExcludedFromCollection(invoiceId: $invoiceId, isExcluded: $isExcluded) {\n      pastUnpaid\n    }\n  }\n"): typeof import('./graphql').SetInvoiceExcludedDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PaymentMethods {\n    paymentMethods {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').PaymentMethodsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {\n    dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {\n      id\n    }\n  }\n"): typeof import('./graphql').DismissProblemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BatchSettlements($patientId: Long!) {\n    batchSettlements(patientId: $patientId) {\n      id\n      periodFrom\n      periodTo\n      settledAt\n      canceledAt\n      totalAmount\n    }\n  }\n"): typeof import('./graphql').BatchSettlementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SettlementCandidates($patientId: Long!, $from: Date!, $to: Date!) {\n    settlementCandidates(patientId: $patientId, from: $from, to: $to) {\n      totalAmount\n      lines {\n        sessionId\n        visitedOn\n        visitKind\n        invoice {\n          balance\n        }\n      }\n      excluded {\n        sessionId\n        visitedOn\n        amount\n        reason\n      }\n    }\n  }\n"): typeof import('./graphql').SettlementCandidatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SettleInvoices($patientId: Long!, $from: Date!, $to: Date!, $methodId: Long!, $total: Decimal!) {\n    settleInvoices(patientId: $patientId, from: $from, to: $to, paymentMethodId: $methodId, confirmedTotal: $total) {\n      settlement {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SettleInvoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelBatchSettlement($id: Long!) {\n    cancelBatchSettlement(id: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').CancelBatchSettlementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query TravelInsuranceStatement($sessionId: Long!) {\n    travelInsuranceStatement(sessionId: $sessionId) {\n      institutionName\n      institutionAddress\n      institutionPhoneNumber\n      patientNumber\n      romanName\n      officialName\n      birthDate\n      visitedOn\n      issuedOn\n      lines {\n        section\n        sectionInEnglish\n        amount\n      }\n      diseaseNames\n      totalAmount\n      paidAmount\n    }\n  }\n"): typeof import('./graphql').TravelInsuranceStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveTravelInsuranceStatement($sessionId: Long!) {\n    saveTravelInsuranceStatement(sessionId: $sessionId) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveTravelInsuranceStatementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeStatementColumn($itemId: Long!, $column: StatementColumn) {\n    changeStatementColumn(calculationItemId: $itemId, column: $column)\n  }\n"): typeof import('./graphql').ChangeStatementColumnDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientCalendar($patientId: Long!, $from: Date!, $to: Date!) {\n    patientCalendar(patientId: $patientId, from: $from, to: $to) {\n      undatedOrderCount\n      days {\n        date\n        dayNumber\n      }\n      rows {\n        doctorName\n        startDate\n        endDate\n        isOpenEnded\n        order {\n          id\n          kind\n          status\n          startDate\n          endDate\n          note\n        }\n        rp {\n          ...RpFields\n        }\n        content {\n          ...OrderContentFields\n        }\n        doses {\n          status\n          performerName\n          task {\n            ...TaskFields\n          }\n          record {\n            ...AdministrationFields\n          }\n        }\n      }\n      receptions {\n        orderId\n        reception {\n          id\n          performedAt\n        }\n      }\n      rehabilitations {\n        record {\n          id\n          orderId\n          startedAt\n          isDeleted\n        }\n      }\n      documents {\n        typeName\n        authorName\n        document {\n          id\n          performedAt\n          content\n        }\n      }\n      measurements {\n        categoryName\n        item {\n          id\n          name\n          unit\n          inputType\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        values {\n          measurementRecordId\n          recordedAt\n          recordedByName\n          value\n          abnormalFlag\n          memo\n        }\n      }\n      labTestResults {\n        name\n        rows {\n          labTest {\n            id\n            name\n            unit\n          }\n          cells {\n            orderId\n            testedOn\n            result {\n              value\n              abnormalFlag\n            }\n          }\n        }\n      }\n      latestBefore {\n        subject\n        name\n        date\n      }\n    }\n  }\n"): typeof import('./graphql').PatientCalendarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentInsuranceMonths($patientId: Long!) {\n    accidentInsuranceMonths(patientId: $patientId) {\n      insurance {\n        id\n        injuredOn\n      }\n      months {\n        id\n        yearMonth\n        scope\n        outcome\n        newOrContinued\n        periodStart\n        periodEnd\n        actualDays\n        claimCount\n      }\n    }\n  }\n"): typeof import('./graphql').AccidentInsuranceMonthsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SuggestAccidentMonth($id: Long!, $scope: AccidentInsuranceMonthScope, $yearMonth: String!) {\n    suggestAccidentInsuranceMonth(accidentInsuranceId: $id, scope: $scope, yearMonth: $yearMonth) {\n      outcome\n      newOrContinued\n      periodStart\n      periodEnd\n      claimCount\n    }\n  }\n"): typeof import('./graphql').SuggestAccidentMonthDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveAccidentMonth($id: Long!, $input: AccidentMonthInput!) {\n    saveAccidentInsuranceMonth(accidentInsuranceId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveAccidentMonthDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DecideAdjustment($id: Long!, $decision: ReviewAdjustmentDecision!, $reason: String) {\n    decideReviewAdjustment(id: $id, decision: $decision, reason: $reason) {\n      isProcessed\n    }\n  }\n"): typeof import('./graphql').DecideAdjustmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmReviewedInsurer($id: Long!, $input: InsurerConfirmationInput) {\n    confirmReviewedInsurer(id: $id, input: $input) {\n      isProcessed\n    }\n  }\n"): typeof import('./graphql').ConfirmReviewedInsurerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReviewMatchCandidates($id: Long!) {\n    reviewMatchCandidates(adjustmentId: $id) {\n      insuranceName\n      patient {\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        totalPoints\n      }\n    }\n  }\n"): typeof import('./graphql').ReviewMatchCandidatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation MatchReviewAdjustment($id: Long!, $receiptId: Long!) {\n    matchReviewAdjustment(id: $id, receiptId: $receiptId) {\n      isProcessed\n    }\n  }\n"): typeof import('./graphql').MatchReviewAdjustmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ClaimFileFields on ClaimFileView {\n    deadline\n    file {\n      id\n      payer\n      purpose\n      scope\n      status\n      fileName\n      storageKey\n      laborOffice\n      receiptCount\n      totalPoints\n      generatedAt\n      submittedAt\n      resultMessage\n      returnFileId\n    }\n    problems {\n      isExcluded\n      patient {\n        id\n        patientNumber\n        name\n      }\n      error {\n        id\n        kind\n        message\n      }\n    }\n  }\n"): typeof import('./graphql').ClaimFileFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      ...ClaimFileFields\n    }\n  }\n"): typeof import('./graphql').ClaimFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MonthReceipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        patient {\n          id\n        }\n        receipt {\n          id\n          status\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').MonthReceiptsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartClaimFile(\n    $claimMonth: String!\n    $payer: UkeFilePayer!\n    $purpose: UkeFilePurpose!\n    $scope: UkeFileScope\n  ) {\n    startClaimFile(claimMonth: $claimMonth, payer: $payer, purpose: $purpose, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').StartClaimFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartAccidentClaimFiles($claimMonth: String!, $scope: UkeFileScope) {\n    startAccidentClaimFiles(claimMonth: $claimMonth, scope: $scope) {\n      file {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').StartAccidentClaimFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SubmitClaimFile($id: Long!) {\n    submitClaimFile(id: $id) {\n      deadline\n    }\n  }\n"): typeof import('./graphql').SubmitClaimFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmClaimFile($id: Long!) {\n    confirmClaimFile(id: $id) {\n      deadline\n    }\n  }\n"): typeof import('./graphql').ConfirmClaimFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Receipts($claimMonth: String!) {\n    receipts(claimMonth: $claimMonth) {\n      receipts {\n        ...ReceiptFields\n      }\n      otherProblems {\n        patient {\n          id\n          name\n        }\n        problem {\n          ...ReceiptProblemFields\n        }\n      }\n    }\n    heldReceipts {\n      ...ReceiptFields\n    }\n  }\n"): typeof import('./graphql').ReceiptsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation OpenReceipts($claimMonth: String!) {\n    openReceipts(claimMonth: $claimMonth) {\n      claimMonth\n    }\n  }\n"): typeof import('./graphql').OpenReceiptsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReleaseReceipt($id: Long!, $claimMonth: String!, $insuranceConfirmed: Boolean) {\n    releaseReceipt(id: $id, claimMonth: $claimMonth, insuranceConfirmed: $insuranceConfirmed) {\n      claimMonth\n    }\n  }\n"): typeof import('./graphql').ReleaseReceiptDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SpecialNoteCodes {\n    specialNoteCodes {\n      label\n    }\n  }\n"): typeof import('./graphql').SpecialNoteCodesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterReceiptRemark($patientId: Long!, $input: ReceiptRemarkInput!) {\n    registerReceiptRemark(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterReceiptRemarkDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateReceiptRemark($id: Long!, $input: ReceiptRemarkInput!) {\n    updateReceiptRemark(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateReceiptRemarkDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterSymptomDescriptions($patientId: Long!, $input: SymptomDescriptionInput!) {\n    registerSymptomDescriptions(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterSymptomDescriptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateSymptomDescriptions($id: Long!, $input: SymptomDescriptionInput!) {\n    updateSymptomDescriptions(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateSymptomDescriptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterSpecialNote($patientId: Long!, $input: SpecialNoteInput!) {\n    registerSpecialNote(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterSpecialNoteDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateSpecialNote($id: Long!, $input: SpecialNoteInput!) {\n    updateSpecialNote(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateSpecialNoteDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AdjustmentFields on ReviewAdjustmentView {\n    doctorName\n    adjustment {\n      id\n      decision\n      itemName\n      pointDifference\n      reason\n      reasonCode\n      receiptId\n    }\n    insurer {\n      currentInsurerNumber\n      insurerNumber\n      symbol\n      number\n      validFrom\n      isConfirmed\n    }\n    request {\n      ...RequestFields\n    }\n  }\n"): typeof import('./graphql').AdjustmentFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment NoticeFields on ReviewNoticeView {\n    isProcessed\n    notice {\n      id\n      kind\n      claimMonth\n      payer\n      receivedAt\n      paidAmount\n    }\n    receipts {\n      patientName\n      patientNumber\n      treatmentMonth\n      scope\n      claimedPoints\n      receivablePoints\n      receivableAmount\n      patient {\n        id\n      }\n      receipt {\n        id\n      }\n      adjustments {\n        ...AdjustmentFields\n      }\n    }\n  }\n"): typeof import('./graphql').NoticeFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReviewNotices($from: String!, $to: String!) {\n    reviewNotices(from: $from, to: $to) {\n      ...NoticeFields\n    }\n  }\n"): typeof import('./graphql').ReviewNoticesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AvailableReviewNotices {\n    availableReviewNotices {\n      id\n      fileName\n      kind\n      payer\n      claimMonth\n    }\n  }\n"): typeof import('./graphql').AvailableReviewNoticesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DownloadReviewNotice($id: Long!) {\n    downloadReviewNotice(id: $id) {\n      storageKey\n    }\n  }\n"): typeof import('./graphql').DownloadReviewNoticeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportReviewNotice($storageKey: String!) {\n    importReviewNotice(storageKey: $storageKey) {\n      isProcessed\n    }\n  }\n"): typeof import('./graphql').ImportReviewNoticeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RequestFields on ReassessmentRequest {\n    id\n    kind\n    status\n    reason\n    result\n    submittedOn\n  }\n"): typeof import('./graphql').RequestFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SubmitReassessment($requestId: Long!) {\n    submitReassessment(requestId: $requestId) {\n      request {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SubmitReassessmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordReassessment($requestId: Long!, $result: ReassessmentRequestResult!) {\n    recordReassessmentResult(requestId: $requestId, result: $result) {\n      id\n    }\n  }\n"): typeof import('./graphql').RecordReassessmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReassessmentDocument($requestId: Long!) {\n    reassessmentDocument(requestId: $requestId) {\n      claimMonth\n      insurerNumber\n      itemName\n      payer\n      pointDifference\n      reviewReason\n      institution {\n        name\n        institutionCode\n        address\n        phoneNumber\n      }\n      patient {\n        name\n        patientNumber\n      }\n      receipt {\n        treatmentMonth\n        scope\n        totalPoints\n      }\n      request {\n        kind\n        reason\n        submittedOn\n      }\n    }\n  }\n"): typeof import('./graphql').ReassessmentDocumentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReceiptPreview($id: Long!, $patientId: Long!, $purpose: UkeFilePurpose!) {\n    receiptPreview(id: $id, purpose: $purpose) {\n      canBeClaimed\n      problems {\n        ...ReceiptProblemFields\n      }\n      outsidePrescriptions {\n        orderId\n        issuedOn\n        rps {\n          rp {\n            id\n          }\n          items {\n            name\n          }\n        }\n      }\n      content {\n        patientName\n        totalPoints\n        dpcPoints\n        burdenRate\n        specialNotes\n        institution {\n          name\n          institutionCode\n        }\n        patient {\n          birthDate\n          sex\n        }\n        insurance {\n          insurerNumber\n          symbol\n          number\n          relationship\n        }\n        subsidies {\n          subsidy {\n            id\n            payerNumber\n            recipientNumber\n          }\n          system {\n            name\n          }\n        }\n        diseases {\n          disease {\n            id\n            displayName\n            isMain\n            startDate\n            outcome\n          }\n        }\n        lines {\n          categoryCode\n          points\n          times\n          items {\n            code\n            name\n            quantity\n            isComment\n            isCombined\n            commentValue\n          }\n        }\n        meals {\n          name\n          count\n          amount\n        }\n        remarks {\n          id\n          text\n          commentMasterId\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n          orderId\n          hospitalizationId\n        }\n        symptomDescriptions {\n          id\n          category\n          text\n          insuranceCombinationId\n          monthFrom\n          monthTo\n          scope\n        }\n      }\n    }\n    receiptSpecialNotes(patientId: $patientId) {\n      id\n      code\n      startDate\n      endDate\n    }\n  }\n"): typeof import('./graphql').ReceiptPreviewDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveReceiptRemark($id: Long!) {\n    removeReceiptRemark(id: $id)\n  }\n"): typeof import('./graphql').RemoveReceiptRemarkDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveSymptomDescriptions($id: Long!) {\n    removeSymptomDescriptions(id: $id)\n  }\n"): typeof import('./graphql').RemoveSymptomDescriptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveSpecialNote($id: Long!) {\n    removeSpecialNote(id: $id)\n  }\n"): typeof import('./graphql').RemoveSpecialNoteDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ReceiptProblemFields on ReceiptProblem {\n    kind\n    message\n    blocksClaim\n  }\n"): typeof import('./graphql').ReceiptProblemFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ReceiptFields on ReceiptView {\n    claimMonth\n    insuranceName\n    payer\n    specialNotes\n    patient {\n      id\n      patientNumber\n      name\n      kana\n    }\n    problems {\n      ...ReceiptProblemFields\n    }\n    receipt {\n      id\n      scope\n      status\n      treatmentMonth\n      periodStart\n      periodEnd\n      actualDays\n      totalPoints\n      insuranceCombinationId\n    }\n  }\n"): typeof import('./graphql').ReceiptFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation HoldReceipt($id: Long!) {\n    holdReceipt(id: $id) {\n      claimMonth\n    }\n  }\n"): typeof import('./graphql').HoldReceiptDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReturnFiles($from: String!, $to: String!) {\n    returnFiles(from: $from, to: $to) {\n      notice\n      file {\n        id\n        kind\n        payer\n        processedMonth\n        uploadedAt\n        submittedAt\n      }\n      receipts {\n        receiptNumber\n        patientName\n        scope\n        state\n        treatmentMonth\n        patient {\n          id\n          patientNumber\n        }\n        receipt {\n          id\n          status\n        }\n        reasons {\n          id\n          code\n          reason\n          isFixed\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').ReturnFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AvailableReturnFiles {\n    availableReturnFiles {\n      id\n      fileName\n      kind\n      payer\n      processedOn\n      downloadableUntil\n    }\n  }\n"): typeof import('./graphql').AvailableReturnFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DownloadReturnFile($id: Long!) {\n    downloadReturnFile(id: $id) {\n      storageKey\n    }\n  }\n"): typeof import('./graphql').DownloadReturnFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportReturnFile($storageKey: String!) {\n    importReturnFile(storageKey: $storageKey) {\n      file {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ImportReturnFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation MarkReturnReason($id: Long!, $isFixed: Boolean!) {\n    markReturnReason(id: $id, isFixed: $isFixed) {\n      notice\n    }\n  }\n"): typeof import('./graphql').MarkReturnReasonDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CreateReclaimFile($id: Long!, $claimMonth: String!) {\n    createReclaimFile(returnFileId: $id, claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n      }\n    }\n  }\n"): typeof import('./graphql').CreateReclaimFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment StatisticFields on ReviewStatistic {\n    code\n    name\n    count\n    reducedPoints\n  }\n"): typeof import('./graphql').StatisticFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ReviewStatistics($from: String!, $to: String!) {\n    reviewStatistics(from: $from, to: $to) {\n      totalCount\n      totalReducedPoints\n      byItem {\n        ...StatisticFields\n      }\n      byReason {\n        ...StatisticFields\n      }\n      byDoctor {\n        ...StatisticFields\n      }\n    }\n  }\n"): typeof import('./graphql').ReviewStatisticsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ClaimWithdrawals($statuses: [ReassessmentRequestStatus!], $month: String) {\n    claimWithdrawals(statuses: $statuses, treatmentMonth: $month) {\n      claimMonth\n      payer\n      patient {\n        id\n        patientNumber\n        name\n      }\n      receipt {\n        id\n        treatmentMonth\n        scope\n      }\n      request {\n        ...RequestFields\n      }\n    }\n  }\n"): typeof import('./graphql').ClaimWithdrawalsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CreateClaimWithdrawal($receiptId: Long!, $reason: String!) {\n    createClaimWithdrawal(receiptId: $receiptId, reason: $reason) {\n      id\n    }\n  }\n"): typeof import('./graphql').CreateClaimWithdrawalDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation FinishConsultation($sessionId: Long!) {\n    finishConsultation(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n"): typeof import('./graphql').FinishConsultationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OlderRecords($sessionId: Long!, $before: DateTime!) {\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n"): typeof import('./graphql').OlderRecordsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation QuoteRecord($sessionId: Long!, $documentId: Long!) {\n    quoteRecord(sessionId: $sessionId, clinicalDocumentId: $documentId) {\n      id\n    }\n  }\n"): typeof import('./graphql').QuoteRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CopyOrder($orderId: Long!, $header: OrderHeaderInput!) {\n    copyOrder(orderId: $orderId, header: $header) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').CopyOrderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SinceLast($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          testedOn\n          result {\n            value\n            abnormalFlag\n          }\n        }\n      }\n    }\n    measurementCategories {\n      items {\n        item {\n          id\n          name\n          unit\n        }\n      }\n    }\n    measurements(patientId: $patientId, from: $from, to: $to) {\n      record {\n        recordedAt\n      }\n      values {\n        measurementItemId\n        value\n        abnormalFlag\n      }\n    }\n  }\n"): typeof import('./graphql').SinceLastDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RecordTemplates {\n    recordTemplates {\n      id\n      name\n      content\n    }\n  }\n"): typeof import('./graphql').RecordTemplatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation InsertRecordTemplate($sessionId: Long!, $id: Long!) {\n    insertRecordTemplate(sessionId: $sessionId, recordTemplateId: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').InsertRecordTemplateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RecordDocument on ClinicalDocument {\n    id\n    content\n    status\n    patientId\n    authorId\n    performedAt\n    sessionId\n  }\n"): typeof import('./graphql').RecordDocumentFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OutpatientRecord($sessionId: Long!) {\n    outpatientRecord(sessionId: $sessionId) {\n      session {\n        id\n        status\n        patientId\n        doctorId\n        scheduledAt\n        patientMemo\n        visitPurposeId\n      }\n      record {\n        ...RecordDocument\n      }\n      pastRecords {\n        ...RecordDocument\n      }\n      editorName\n      isEditable\n      aiConfirmedBy\n    }\n  }\n"): typeof import('./graphql').OutpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OpenConfirmations {\n    confirmationRequests {\n      id\n      patientId\n      clinicalDocumentId\n      patientDiseaseId\n      requestedBy\n    }\n  }\n"): typeof import('./graphql').OpenConfirmationsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation OpenOutpatientRecord($sessionId: Long!) {\n    openOutpatientRecord(sessionId: $sessionId) {\n      isEditable\n    }\n  }\n"): typeof import('./graphql').OpenOutpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CloseOutpatientRecord($sessionId: Long!) {\n    closeOutpatientRecord(sessionId: $sessionId)\n  }\n"): typeof import('./graphql').CloseOutpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation KeepOutpatientRecordOpen($sessionId: Long!) {\n    keepOutpatientRecordOpen(sessionId: $sessionId)\n  }\n"): typeof import('./graphql').KeepOutpatientRecordOpenDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveOutpatientRecord($sessionId: Long!, $input: RecordInput!) {\n    saveOutpatientRecord(sessionId: $sessionId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveOutpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchDiseases($keyword: String!) {\n    searchDiseases(keyword: $keyword) {\n      code\n      name\n      icd10Code\n    }\n  }\n"): typeof import('./graphql').SearchDiseasesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ComposeDisease($code: String!, $modifiers: [DiseaseModifierInput!], $isSuspected: Boolean) {\n    composeDisease(diseaseCode: $code, modifiers: $modifiers, isSuspected: $isSuspected) {\n      displayName\n      icd10Code\n    }\n  }\n"): typeof import('./graphql').ComposeDiseaseDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterDisease($patientId: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    registerPatientDisease(patientId: $patientId, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterDiseaseDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateDisease($id: Long!, $doctorId: Long, $input: DiseaseInput!) {\n    updatePatientDisease(id: $id, doctorId: $doctorId, input: $input) {\n      disease {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateDiseaseDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientDiseases($patientId: Long!) {\n    patientDiseases(patientId: $patientId) {\n      disease {\n        id\n        displayName\n        isMain\n        isSuspected\n        scope\n        startDate\n        endDate\n        outcome\n        status\n        dpcRole\n        insuranceCombinationId\n        showsOnReceipt\n        isForStatistics\n        isWorkRelated\n        managementFee\n        patientTrafficAccidentId\n      }\n      master {\n        code\n        name\n        icd10Code\n      }\n      modifiers {\n        modifierCode\n        name\n        position\n      }\n    }\n  }\n"): typeof import('./graphql').PatientDiseasesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InsuranceCombinations($patientId: Long!, $on: Date!) {\n    insuranceCombinations(patientId: $patientId, on: $on) {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').InsuranceCombinationsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateDiseaseOutcomes($ids: [Long!]!, $outcome: PatientDiseaseOutcome!, $endDate: Date!, $doctorId: Long) {\n    updateDiseaseOutcomes(ids: $ids, outcome: $outcome, endDate: $endDate, doctorId: $doctorId) {\n      disease {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateDiseaseOutcomesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostEstimatePreview($sessionId: Long, $hospitalizationId: Long, $through: Date) {\n    previewCostEstimate(sessionId: $sessionId, hospitalizationId: $hospitalizationId, through: $through) {\n      hasJapaneseInsurance\n      insuranceName\n      yenPerPoint\n      points\n      calculatedAmount\n      burdenLimit\n      contents\n      problems\n    }\n  }\n"): typeof import('./graphql').CostEstimatePreviewDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostEstimates($patientId: Long!) {\n    costEstimates(patientId: $patientId) {\n      estimate {\n        id\n        sessionId\n        hospitalizationId\n        lowAmount\n        highAmount\n        presentedBy\n        presentedAt\n        answer\n      }\n      currentAmount\n      isNearLimit\n    }\n  }\n"): typeof import('./graphql').CostEstimatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveCostEstimate($input: CostEstimateInput!) {\n    saveCostEstimate(input: $input) {\n      isNearLimit\n    }\n  }\n"): typeof import('./graphql').SaveCostEstimateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SelfPayStandards {\n    selfPayStandards {\n      id\n      yenPerPoint\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').SelfPayStandardsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveSelfPayStandard($id: Long, $input: SelfPayStandardInput!) {\n    saveSelfPayStandard(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveSelfPayStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteSelfPayStandard($id: Long!) {\n    deleteSelfPayStandard(id: $id)\n  }\n"): typeof import('./graphql').DeleteSelfPayStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveExplanation($id: Long!, $input: ExplanationAnswerInput!) {\n    saveExplanation(id: $id, input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n"): typeof import('./graphql').SaveExplanationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DiscardExplanation($id: Long!) {\n    discardExplanation(id: $id)\n  }\n"): typeof import('./graphql').DiscardExplanationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmExplanation($id: Long!) {\n    confirmExplanation(id: $id) {\n      ...ExplanationRecordFields\n    }\n  }\n"): typeof import('./graphql').ConfirmExplanationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CorrectExplanation($id: Long!, $reason: String!) {\n    correctExplanation(id: $id, reason: $reason) {\n      ...ExplanationRecordFields\n    }\n  }\n"): typeof import('./graphql').CorrectExplanationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartExplanation($input: ExplanationStartInput!) {\n    startExplanation(input: $input) {\n      ...ExplanationRecordFields\n    }\n  }\n"): typeof import('./graphql').StartExplanationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ExplanationFormFields on ExplanationFormView {\n    form {\n      id\n      name\n      version\n      isImportant\n      questions\n      registeredBy\n      approvedBy\n      validFrom\n      validTo\n    }\n    texts {\n      id\n      language\n      content\n      origin\n      backTranslation\n      status\n    }\n    state\n    usedCount\n    problems\n  }\n"): typeof import('./graphql').ExplanationFormFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ExplanationRecordFields on ExplanationRecordView {\n    record {\n      id\n      patientId\n      sessionId\n      hospitalizationId\n      explanationFormId\n      explainedBy\n      listener\n      language\n      interpretation\n      interpreterName\n      interpretationReason\n      shownJapanese\n      shownTranslation\n      addedText\n      patientWords\n      understanding\n      decision\n      decisionReason\n      signatureFileId\n      startedAt\n      endedAt\n      isLateEntry\n      status\n      previousRecordId\n      correctionReason\n    }\n    formName\n    formVersion\n    isImportant\n    questions\n    missing\n  }\n"): typeof import('./graphql').ExplanationRecordFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExplanationForms {\n    explanationForms {\n      ...ExplanationFormFields\n    }\n  }\n"): typeof import('./graphql').ExplanationFormsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExplanationRecords($patientId: Long!) {\n    explanationRecords(patientId: $patientId) {\n      ...ExplanationRecordFields\n    }\n  }\n"): typeof import('./graphql').ExplanationRecordsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveExplanationForm($id: Long, $input: ExplanationFormInput!) {\n    saveExplanationForm(id: $id, input: $input) {\n      ...ExplanationFormFields\n    }\n  }\n"): typeof import('./graphql').SaveExplanationFormDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ApproveExplanationForm($id: Long!) {\n    approveExplanationForm(id: $id) {\n      ...ExplanationFormFields\n    }\n  }\n"): typeof import('./graphql').ApproveExplanationFormDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteExplanationForm($id: Long!) {\n    deleteExplanationForm(id: $id)\n  }\n"): typeof import('./graphql').DeleteExplanationFormDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query FacilityFiling($id: Long!) {\n    facilityFiling(id: $id) {\n      canSubmit\n      formNumbers\n      standard {\n        id\n        name\n        notation\n      }\n      criteria {\n        from\n        to\n        months\n        shortage\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').FacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecalculateFacilityFiling($id: Long!) {\n    recalculateFacilityFiling(id: $id) {\n      canSubmit\n    }\n  }\n"): typeof import('./graphql').RecalculateFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExportFacilityFiling($id: Long!) {\n    exportFacilityFiling(id: $id)\n  }\n"): typeof import('./graphql').ExportFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SubmitFacilityFiling($id: Long!, $submittedOn: Date) {\n    submitFacilityFiling(id: $id, submittedOn: $submittedOn) {\n      id\n    }\n  }\n"): typeof import('./graphql').SubmitFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardStaffing($wardId: Long!, $yearMonth: String!) {\n    wardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n      nightExcessHours\n      nightExcessMonths\n      nightNurses\n      notice\n      nursingRatio\n      patientsFrom\n      patientsTo\n      report {\n        averageNightHours\n        averagePatients\n        nursesPerDay\n        requiredNurses\n        status\n      }\n      people {\n        countedHours\n        excludedHours\n        isNurse\n        nightExclusion\n        nightHours\n        staff {\n          id\n          name\n          occupation\n        }\n        shifts {\n          id\n          startsAt\n          endsAt\n          excludedMinutes\n          nightMinutes\n          isNightOnly\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WardStaffingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportNursingShifts(\n    $wardId: Long!\n    $yearMonth: String!\n    $nightStartsAt: String!\n    $csv: String!\n    $isCheckOnly: Boolean\n  ) {\n    importNursingShifts(\n      wardId: $wardId\n      yearMonth: $yearMonth\n      nightStartsAt: $nightStartsAt\n      csv: $csv\n      isCheckOnly: $isCheckOnly\n    ) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportNursingShiftsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CorrectNursingShift($id: Long!, $excludedMinutes: Int!, $nightMinutes: Int!) {\n    correctNursingShift(id: $id, excludedMinutes: $excludedMinutes, nightMinutes: $nightMinutes) {\n      meetsRatio\n    }\n  }\n"): typeof import('./graphql').CorrectNursingShiftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmWardStaffing($wardId: Long!, $yearMonth: String!) {\n    confirmWardStaffing(wardId: $wardId, yearMonth: $yearMonth) {\n      meetsRatio\n    }\n  }\n"): typeof import('./graphql').ConfirmWardStaffingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExportForm9($wardId: Long!, $yearMonth: String!) {\n    exportForm9(wardId: $wardId, yearMonth: $yearMonth)\n  }\n"): typeof import('./graphql').ExportForm9Document;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PrepareFacilityFiling($input: FacilityFilingInput!) {\n    prepareFacilityFiling(input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').PrepareFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAcceptedStandard($input: AcceptedStandardInput!) {\n    registerAcceptedStandard(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterAcceptedStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterFacilityTask($input: FacilityTaskInput!) {\n    registerFacilityTask(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterFacilityTaskDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EnterCriterionResult(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $numerator: Decimal!\n    $denominator: Decimal!\n  ) {\n    enterCriterionResult(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      numerator: $numerator\n      denominator: $denominator\n    ) {\n      id\n    }\n  }\n"): typeof import('./graphql').EnterCriterionResultDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DecideFacilityCriterion(\n    $criterionId: Long!\n    $standardId: Long!\n    $yearMonth: String!\n    $decision: FacilityCriterionResultDecision!\n  ) {\n    decideFacilityCriterion(\n      facilityCriterionId: $criterionId\n      facilityStandardId: $standardId\n      yearMonth: $yearMonth\n      decision: $decision\n    ) {\n      id\n    }\n  }\n"): typeof import('./graphql').DecideFacilityCriterionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CompleteFacilityTask($id: Long!) {\n    completeFacilityTask(id: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').CompleteFacilityTaskDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AcceptFacilityFiling($id: Long!, $number: String!, $acceptedOn: Date!, $transitionalUntil: Date) {\n    acceptFacilityFiling(\n      id: $id\n      acceptanceNumber: $number\n      acceptedOn: $acceptedOn\n      transitionalUntil: $transitionalUntil\n    ) {\n      validFrom\n    }\n  }\n"): typeof import('./graphql').AcceptFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReturnFacilityFiling($id: Long!, $reason: String!) {\n    returnFacilityFiling(id: $id, reason: $reason) {\n      id\n    }\n  }\n"): typeof import('./graphql').ReturnFacilityFilingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation WithdrawFacilityStandard($id: Long!, $lastDay: Date!) {\n    withdrawFacilityStandard(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').WithdrawFacilityStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveFacilityFilingCopy($id: Long!, $storageKey: String!) {\n    saveFacilityFilingCopy(id: $id, storageKey: $storageKey) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveFacilityFilingCopyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecalculateFacilityCriteria($yearMonth: String!) {\n    recalculateFacilityCriteria(yearMonth: $yearMonth) {\n      mark\n    }\n  }\n"): typeof import('./graphql').RecalculateFacilityCriteriaDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CriterionFields on FacilityCriterion {\n    id\n    name\n    notation\n    comparison\n    threshold\n    formula\n    exclusion\n    formNumber\n    periodType\n  }\n"): typeof import('./graphql').CriterionFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CriterionResultFields on FacilityCriterionResult {\n    value\n    numerator\n    denominator\n    judgement\n    decision\n    yearMonth\n  }\n"): typeof import('./graphql').CriterionResultFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment FacilityTaskFields on FacilityTask {\n    id\n    kind\n    dueOn\n    graceUntil\n    formNumber\n    facilityStandardId\n    completedOn\n  }\n"): typeof import('./graphql').FacilityTaskFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query FacilityStandards($yearMonth: String!) {\n    facilityStandards {\n      id\n      name\n      notation\n      status\n      wardId\n      acceptanceNumber\n      acceptedOn\n      submittedOn\n      validFrom\n      validTo\n      returnedReason\n      coveredNotations\n      copyStorageKey\n      nursingRatio\n      nursingNeedType\n      transitionalUntil\n      suspendedFrom\n      suspendedTo\n    }\n    facilityCriteriaStatus(yearMonth: $yearMonth) {\n      mark\n      standard {\n        id\n      }\n      criteria {\n        mark\n        isAutomatic\n        isUnconfirmed\n        margin\n        unmetMonths\n        toleratedMonths\n        changeDueOn\n        changeEffectiveFrom\n        criterion {\n          ...CriterionFields\n        }\n        result {\n          ...CriterionResultFields\n        }\n      }\n    }\n    facilityTasks {\n      ...FacilityTaskFields\n    }\n    facilityTaskNotices {\n      daysLeft\n      task {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').FacilityStandardsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientFileFolders {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').PatientFileFoldersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdatePatientFile($id: Long!, $input: PatientFileInput!) {\n    updatePatientFile(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdatePatientFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeletePatientFile($id: Long!) {\n    deletePatientFile(id: $id, acceptsWarnings: true)\n  }\n"): typeof import('./graphql').DeletePatientFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientFiles($patientId: Long!) {\n    patientFiles(patientId: $patientId) {\n      id\n      title\n      memo\n      mimeType\n      storageKey\n      uploadedAt\n      patientFileFolderId\n    }\n  }\n"): typeof import('./graphql').PatientFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SavePatientFile($patientId: Long!, $storageKey: String!, $input: PatientFileInput!) {\n    savePatientFile(patientId: $patientId, storageKey: $storageKey, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SavePatientFileDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ForeignMedicineCandidate($id: Long!) {\n    foreignMedicineCandidate(id: $id) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n"): typeof import('./graphql').ForeignMedicineCandidateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CheckForeignMedicine($id: Long!, $input: ForeignMedicineInput!) {\n    checkForeignMedicine(id: $id, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').CheckForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation GiveUpForeignMedicine($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').GiveUpForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ForeignMedicineFields on ForeignMedicineView {\n    medicine {\n      id\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      isTraditional\n      sourceName\n      sourceUrl\n      checkedBy\n      checkedOn\n    }\n    ingredients {\n      id\n      name\n      strength\n      facilityMedicineId\n      facilityMedicineName\n    }\n    needsReview\n  }\n"): typeof import('./graphql').ForeignMedicineFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PatientForeignMedicineFields on PatientForeignMedicineView {\n    record {\n      id\n      patientId\n      photoFileId\n      readText\n      usageByPatient\n      status\n      patientConfirmedAt\n      checkedBy\n      checkedAt\n      endedOn\n    }\n    medicine {\n      ...ForeignMedicineFields\n    }\n    matches {\n      ingredientName\n      facilityMedicineId\n      facilityMedicineName\n      currentOrders\n      allergyNames\n    }\n  }\n"): typeof import('./graphql').PatientForeignMedicineFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ForeignMedicineReadingFields on ForeignMedicineReading {\n    result\n    madeBy\n    lines\n    candidate {\n      country\n      name\n      genericName\n      approvalNumber\n      dosageForm\n      ingredients {\n        name\n        strength\n      }\n    }\n    known {\n      ...ForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').ForeignMedicineReadingFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientForeignMedicines($patientId: Long!) {\n    patientForeignMedicines(patientId: $patientId) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').PatientForeignMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndForeignMedicine($id: Long!, $endedOn: Date) {\n    endForeignMedicine(id: $id, endedOn: $endedOn) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').EndForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmForeignMedicineByPatient($id: Long!, $usageByPatient: String!) {\n    confirmForeignMedicineByPatient(id: $id, usageByPatient: $usageByPatient) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').ConfirmForeignMedicineByPatientDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeletePatientForeignMedicine($id: Long!) {\n    deletePatientForeignMedicine(id: $id)\n  }\n"): typeof import('./graphql').DeletePatientForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReadForeignMedicine($storageKey: String!) {\n    readForeignMedicine(storageKey: $storageKey) {\n      ...ForeignMedicineReadingFields\n    }\n  }\n"): typeof import('./graphql').ReadForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SavePatientForeignMedicine($patientId: Long!, $input: PatientForeignMedicineInput!) {\n    savePatientForeignMedicine(patientId: $patientId, input: $input) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').SavePatientForeignMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation MarkForeignMedicineUnknown($id: Long!) {\n    markForeignMedicineUnknown(id: $id) {\n      ...PatientForeignMedicineFields\n    }\n  }\n"): typeof import('./graphql').MarkForeignMedicineUnknownDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InstitutionHintRules {\n    institutionHintRules {\n      itemName\n      checkedByName\n      registeredByName\n      origin\n      rule {\n        id\n        reviewAdjustmentId\n        returnReasonId\n        procedureCode\n        medicineCode\n        requirement\n        message\n        responsibleRole\n        status\n        validFrom\n        stoppedOn\n        stopReason\n        registeredAt\n      }\n    }\n  }\n"): typeof import('./graphql').InstitutionHintRulesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HintRuleDraft($reviewAdjustmentId: Long, $returnReasonId: Long) {\n    institutionHintRuleDraft(reviewAdjustmentId: $reviewAdjustmentId, returnReasonId: $returnReasonId) {\n      procedureCode\n      medicineCode\n      itemName\n      origin\n      requirement\n      message\n      responsibleRole\n      pastCount\n      pastPoints\n      nationalRules {\n        id\n        ruleType\n        source\n      }\n    }\n  }\n"): typeof import('./graphql').HintRuleDraftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query TryHintRule($input: InstitutionHintRuleInput!) {\n    tryInstitutionHintRule(input: $input) {\n      matched\n      total\n      isTooMany\n      includesOriginal\n      examples {\n        serviceDate\n        sessionId\n        hospitalizationId\n        patient {\n          name\n          patientNumber\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').TryHintRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveHintRule($id: Long, $input: InstitutionHintRuleInput!) {\n    saveInstitutionHintRule(id: $id, input: $input) {\n      origin\n    }\n  }\n"): typeof import('./graphql').SaveHintRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ActivateHintRule($id: Long!, $checkedBy: Long!, $validFrom: Date!) {\n    activateInstitutionHintRule(id: $id, checkedBy: $checkedBy, validFrom: $validFrom) {\n      origin\n    }\n  }\n"): typeof import('./graphql').ActivateHintRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StopHintRule($id: Long!, $reason: String!) {\n    stopInstitutionHintRule(id: $id, reason: $reason) {\n      origin\n    }\n  }\n"): typeof import('./graphql').StopHintRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HintStatistics($from: Date!, $to: Date!, $departmentId: Long, $isInpatient: Boolean) {\n    calculationHintStatistics(from: $from, to: $to, departmentId: $departmentId, isInpatient: $isInpatient) {\n      procedureCode\n      itemName\n      kind\n      shown\n      resolved\n      notDone\n      notApplicable\n      alreadyWritten\n      proceeded\n      confirmedPoints\n      needsReview\n      setting {\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n      }\n    }\n  }\n"): typeof import('./graphql').HintStatisticsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HintExcerpts($procedureCode: String!, $kind: CalculationHintKind!, $from: Date!, $to: Date!) {\n    hintExcerpts(procedureCode: $procedureCode, kind: $kind, from: $from, to: $to) {\n      serviceDate\n      text\n    }\n  }\n"): typeof import('./graphql').HintExcerptsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query TryHintSetting($input: HintSettingInput!) {\n    tryHintSetting(input: $input) {\n      shownBefore\n      shownAfter\n    }\n  }\n"): typeof import('./graphql').TryHintSettingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveHintSetting($input: HintSettingInput!) {\n    saveHintSetting(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveHintSettingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HintSettings {\n    hintSettings {\n      itemName\n      changedByName\n      isAbolished\n      setting {\n        id\n        procedureCode\n        kind\n        isEnabled\n        extraKeywords\n        responsibleRole\n        reason\n        validFrom\n      }\n    }\n  }\n"): typeof import('./graphql').HintSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment HintFields on CalculationHintView {\n    itemName\n    answeredByName\n    canAnswer\n    patient {\n      id\n      patientNumber\n      name\n    }\n    hint {\n      id\n      sessionId\n      hospitalizationId\n      serviceDate\n      lastServiceDate\n      hintKey\n      kind\n      severity\n      message\n      source\n      responsibleRole\n      status\n      answer\n      answeredAt\n    }\n  }\n"): typeof import('./graphql').HintFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RefreshHints($sessionId: Long!) {\n    refreshCalculationHints(sessionId: $sessionId) {\n      isEnabled\n      isAvailable\n      hints {\n        ...HintFields\n      }\n    }\n  }\n"): typeof import('./graphql').RefreshHintsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Hints($sessionId: Long, $hospitalizationId: Long) {\n    calculationHints(sessionId: $sessionId, hospitalizationId: $hospitalizationId) {\n      ...HintFields\n    }\n  }\n"): typeof import('./graphql').HintsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OpenHints {\n    openCalculationHints {\n      ...HintFields\n    }\n  }\n"): typeof import('./graphql').OpenHintsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AnswerHint($id: Long!, $answer: CalculationHintAnswer!) {\n    answerCalculationHint(id: $id, answer: $answer) {\n      ...HintFields\n    }\n  }\n"): typeof import('./graphql').AnswerHintDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReassignHint($id: Long!, $responsibleRole: ResponsibleRole!) {\n    reassignCalculationHint(id: $id, responsibleRole: $responsibleRole) {\n      ...HintFields\n    }\n  }\n"): typeof import('./graphql').ReassignHintDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment InquiryFields on CalculationInquiryView {\n    doctorName\n    requestedByName\n    repliedByName\n    sessionId\n    hospitalizationId\n    source\n    overdueDays\n    patient {\n      id\n      patientNumber\n      name\n    }\n    inquiry {\n      id\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      subject\n      questionType\n      question\n      requestedAt\n      doctorId\n      dueOn\n      status\n      answer\n      reply\n      repliedAt\n    }\n  }\n"): typeof import('./graphql').InquiryFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Inquiries(\n    $statuses: [CalculationInquiryStatus!]\n    $doctorId: Long\n    $sessionAccountingId: Long\n    $costCalendarId: Long\n  ) {\n    calculationInquiries(\n      statuses: $statuses\n      doctorId: $doctorId\n      sessionAccountingId: $sessionAccountingId\n      costCalendarId: $costCalendarId\n    ) {\n      ...InquiryFields\n    }\n  }\n"): typeof import('./graphql').InquiriesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InquiryDraft($problemReportId: Long!) {\n    calculationInquiryDraft(problemReportId: $problemReportId) {\n      serviceDate\n      subject\n      source\n      doctorId\n      dueOn\n      latestDueOn\n      sentCount\n      patient {\n        name\n        patientNumber\n      }\n    }\n  }\n"): typeof import('./graphql').InquiryDraftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SendInquiry($input: CalculationInquiryInput!) {\n    sendCalculationInquiry(input: $input) {\n      ...InquiryFields\n    }\n  }\n"): typeof import('./graphql').SendInquiryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReplyInquiry($id: Long!, $answer: CalculationInquiryAnswer!, $reply: String) {\n    replyCalculationInquiry(id: $id, answer: $answer, reply: $reply) {\n      ...InquiryFields\n    }\n  }\n"): typeof import('./graphql').ReplyInquiryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation FinishInquiry($id: Long!) {\n    finishCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n"): typeof import('./graphql').FinishInquiryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelInquiry($id: Long!) {\n    cancelCalculationInquiry(id: $id) {\n      ...InquiryFields\n    }\n  }\n"): typeof import('./graphql').CancelInquiryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RecordRequirements($revisionId: Long!) {\n    recordRequirements(scoreTableRevisionId: $revisionId) {\n      id\n      calculationRuleId\n      role\n      name\n      keywords\n      recordKind\n      responsibleRole\n      source\n    }\n  }\n"): typeof import('./graphql').RecordRequirementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RulesForRequirements($revisionId: Long!) {\n    calculationRules(scoreTableRevisionId: $revisionId) {\n      id\n      ruleType\n      medicalProcedureMasterId\n      needsRecord\n      needsDocument\n      source\n    }\n  }\n"): typeof import('./graphql').RulesForRequirementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveRecordRequirement($id: Long, $input: RecordRequirementInput!) {\n    saveRecordRequirement(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveRecordRequirementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveRecordRequirement($id: Long!) {\n    removeRecordRequirement(id: $id)\n  }\n"): typeof import('./graphql').RemoveRecordRequirementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query TryRecordKeywords($keywords: String!, $text: String!) {\n    tryRecordKeywords(keywords: $keywords, text: $text) {\n      missing\n      warnings\n      found {\n        keyword\n        start\n        end\n      }\n    }\n  }\n"): typeof import('./graphql').TryRecordKeywordsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportInpatientCosts($hospitalizationId: Long!, $from: Date, $to: Date) {\n    importInpatientCosts(hospitalizationId: $hospitalizationId, from: $from, to: $to) {\n      id\n    }\n  }\n"): typeof import('./graphql').ImportInpatientCostsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeCalendarCounts($unitId: Long!, $counts: [DailyCountInput!]!) {\n    changeCalendarCounts(calculationUnitId: $unitId, counts: $counts) {\n      totalPoints\n    }\n  }\n"): typeof import('./graphql').ChangeCalendarCountsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeCalendarRow($change: CalendarUnitChangeInput!) {\n    changeCalendarRow(change: $change) {\n      totalPoints\n    }\n  }\n"): typeof import('./graphql').ChangeCalendarRowDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation LockCostCalendar($id: Long!) {\n    lockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n"): typeof import('./graphql').LockCostCalendarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UnlockCostCalendar($id: Long!) {\n    unlockCostCalendar(id: $id) {\n      isLocked\n    }\n  }\n"): typeof import('./graphql').UnlockCostCalendarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ResolveInpatientCostConflict($id: Long!, $resolution: CostSyncConflictResolution!) {\n    resolveInpatientCostConflict(conflictId: $id, resolution: $resolution) {\n      totalPoints\n    }\n  }\n"): typeof import('./graphql').ResolveInpatientCostConflictDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetHospitalizationInsurance($id: Long!, $combinationId: Long!, $startDate: Date!) {\n    setHospitalizationInsurance(hospitalizationId: $id, insuranceCombinationId: $combinationId, startDate: $startDate) {\n      insuranceName\n    }\n  }\n"): typeof import('./graphql').SetHospitalizationInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteCostCalendar($id: Long!) {\n    deleteCostCalendar(id: $id)\n  }\n"): typeof import('./graphql').DeleteCostCalendarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostCalendarRevisions($calendarId: Long!) {\n    costCalendarRevisions(calendarId: $calendarId) {\n      ...RevisionFields\n    }\n  }\n"): typeof import('./graphql').CostCalendarRevisionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CalendarInvoice($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      calendar {\n        id\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').CalendarInvoiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostCalendars($hospitalizationId: Long!) {\n    costCalendars(hospitalizationId: $hospitalizationId) {\n      id\n      yearMonth\n    }\n    hospitalization(id: $hospitalizationId) {\n      insuranceName\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      ward {\n        name\n      }\n      room {\n        name\n        bedCount\n      }\n      location {\n        bedPosition\n      }\n    }\n    movementHistory(hospitalizationId: $hospitalizationId) {\n      locations {\n        isCompleted\n        movedAt\n        wardId\n      }\n      departments {\n        isCompleted\n        startDate\n        departmentId\n      }\n    }\n  }\n"): typeof import('./graphql').CostCalendarsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostCalendar($id: Long!) {\n    costCalendar(id: $id) {\n      totalPoints\n      dpcPoints\n      patientAmount\n      privateAmount\n      burdenProblems\n      missingDates\n      calendar {\n        id\n        yearMonth\n        isLocked\n        hospitalizationId\n      }\n      patient {\n        id\n        name\n      }\n      charges {\n        insuranceCombinationId\n        insuranceName\n        insuranceAmount\n        mealAmount\n        isLimited\n        yenPerPoint\n        accident {\n          ...AccidentChargeFields\n        }\n      }\n      rows {\n        departmentName\n        insuranceName\n        totalPoints\n        unit {\n          id\n          categoryCode\n          claimType\n          insuranceCombinationId\n          departmentId\n          isAutoCalculated\n          accidentSite\n          points\n          feeAmount\n          times\n        }\n        items {\n          ...ItemFields\n        }\n        days {\n          date\n          count\n        }\n      }\n      conflicts {\n        serviceDate\n        orderKind\n        conflict {\n          id\n          reason\n        }\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n"): typeof import('./graphql').CostCalendarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CopyFromPreviousMonth($calendarId: Long!, $unitIds: [Long!]!) {\n    copyFromPreviousMonth(calendarId: $calendarId, calculationUnitIds: $unitIds) {\n      totalPoints\n    }\n  }\n"): typeof import('./graphql').CopyFromPreviousMonthDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CostCalendarDay($calendarId: Long!, $date: Date!) {\n    costCalendarDay(calendarId: $calendarId, date: $date) {\n      totalPoints\n      units {\n        ...UnitFields\n      }\n      bundledItems {\n        calculationItemId\n        name\n        bundledBy\n        containers\n      }\n      problems {\n        ...ProblemFields\n      }\n    }\n  }\n"): typeof import('./graphql').CostCalendarDayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EditCalendarDay(\n    $calendarId: Long!\n    $date: Date!\n    $changes: [CalendarUnitChangeInput!]\n    $additions: [CalculationUnitInput!]\n  ) {\n    editCalendarDay(calendarId: $calendarId, date: $date, changes: $changes, additions: $additions) {\n      totalPoints\n    }\n  }\n"): typeof import('./graphql').EditCalendarDayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment DpcClass on DpcClassification {\n    code\n    diseaseName\n    day1\n    day2\n    day3\n    points1\n    points2\n    points3\n    isFeeForService\n  }\n"): typeof import('./graphql').DpcClassFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DpcCoding($hospitalizationId: Long!) {\n    dpcCoding(hospitalizationId: $hospitalizationId) {\n      periodStart\n      isSameSeries\n      obstacles\n      doubts\n      feeForServiceReason\n      feeForServiceTreatments\n      bundledTreatments\n      coding {\n        status\n        decidedAt\n      }\n      classification {\n        ...DpcClass\n      }\n      candidates {\n        judgements\n        classification {\n          ...DpcClass\n        }\n      }\n      stage {\n        period\n        dayNumber\n        points\n      }\n      diseases {\n        disease {\n          id\n          displayName\n          dpcRole\n        }\n        master {\n          icd10Code\n        }\n      }\n      monthlyAmounts {\n        id\n        yearMonth\n        days1\n        days2\n        days3\n        points\n        adjustmentPoints\n      }\n    }\n  }\n"): typeof import('./graphql').DpcCodingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DecideDpcCoding($hospitalizationId: Long!, $code: String) {\n    decideDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n"): typeof import('./graphql').DecideDpcCodingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmDpcCoding($hospitalizationId: Long!, $code: String) {\n    confirmDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {\n      periodStart\n    }\n  }\n"): typeof import('./graphql').ConfirmDpcCodingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SwitchDpcToFeeForService($hospitalizationId: Long!, $reason: String!) {\n    switchDpcToFeeForService(hospitalizationId: $hospitalizationId, reason: $reason) {\n      periodStart\n    }\n  }\n"): typeof import('./graphql').SwitchDpcToFeeForServiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query EstimateInpatientCharges($hospitalizationId: Long!, $through: Date!) {\n    estimateInpatientCharges(hospitalizationId: $hospitalizationId, through: $through) {\n      totalAmount\n      months {\n        yearMonth\n        points\n        amount\n        problems\n      }\n    }\n  }\n"): typeof import('./graphql').EstimateInpatientChargesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InpatientBillings($yearMonth: String!) {\n    inpatientBillings(yearMonth: $yearMonth) {\n      state\n      redProblems\n      calendar {\n        id\n        isLocked\n      }\n      hospitalization {\n        id\n        admittedOn\n        dischargedOn\n        status\n      }\n      patient {\n        id\n        patientNumber\n        name\n        kana\n      }\n      invoice {\n        ...InvoiceFields\n      }\n    }\n  }\n"): typeof import('./graphql').InpatientBillingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query FailedCostSyncs($date: Date!) {\n    inpatientCostSyncs(date: $date, status: \"失敗\") {\n      patient {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').FailedCostSyncsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation StartInvoiceBatch($calendarIds: [Long!]!) {\n    startInpatientInvoiceBatch(costCalendarIds: $calendarIds) {\n      batch {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').StartInvoiceBatchDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CreateInpatientInvoice($calendarId: Long!, $overriddenAmount: Decimal, $overriddenMealAmount: Decimal) {\n    createInpatientInvoice(\n      costCalendarId: $calendarId\n      overriddenAmount: $overriddenAmount\n      overriddenMealAmount: $overriddenMealAmount\n    ) {\n      calendar {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').CreateInpatientInvoiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmInpatientInvoices($ids: [Long!]!) {\n    confirmInpatientInvoices(invoiceIds: $ids) {\n      calendar {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmInpatientInvoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelInpatientInvoice($id: Long!) {\n    cancelInpatientInvoice(invoiceId: $id) {\n      calendar {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').CancelInpatientInvoiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PrintInpatientInvoices($ids: [Long!]!) {\n    printInpatientInvoices(invoiceIds: $ids) {\n      skippedInvoiceIds\n      documents {\n        ...InpatientDocument\n      }\n    }\n  }\n"): typeof import('./graphql').PrintInpatientInvoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportLabResults($csv: String!, $isCheckOnly: Boolean!) {\n    importLabTestResults(csv: $csv, isCheckOnly: $isCheckOnly) {\n      accepted {\n        line\n        orderId\n        labTestName\n        value\n        abnormalFlag\n      }\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportLabResultsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query LabResults($patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      name\n      rows {\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        cells {\n          orderId\n          testedOn\n          isWaiting\n          result {\n            value\n            abnormalFlag\n            comment\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').LabResultsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query LabResultSheet($orderId: Long!, $patientId: Long!, $from: Date!, $to: Date!) {\n    labTestResultSheet(orderId: $orderId) {\n      entries {\n        category\n        enteredByName\n        labTest {\n          id\n          name\n          unit\n        }\n        range {\n          lowerLimit\n          upperLimit\n        }\n        result {\n          value\n          abnormalFlag\n          comment\n          source\n          enteredAt\n        }\n      }\n    }\n    labTestResults(patientId: $patientId, from: $from, to: $to) {\n      rows {\n        labTest {\n          id\n        }\n        cells {\n          testedOn\n          result {\n            value\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').LabResultSheetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EnterLabResults($orderId: Long!, $results: [LabTestResultInput!]!) {\n    enterLabTestResults(orderId: $orderId, results: $results) {\n      order {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').EnterLabResultsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query LabResultHistory($orderId: Long!, $labTestId: Long!) {\n    labTestResultHistory(orderId: $orderId, labTestId: $labTestId) {\n      enteredByName\n      result {\n        id\n        value\n        enteredAt\n      }\n    }\n  }\n"): typeof import('./graphql').LabResultHistoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SavePatientLanguage($patientId: Long!, $input: PatientLanguageInput!) {\n    savePatientLanguage(patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n"): typeof import('./graphql').SavePatientLanguageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PatientLanguageFields on PatientLanguage {\n    patientId\n    spokenLanguage\n    needsInterpreter\n    careRequest\n    names {\n      id\n      kind\n      name\n      source\n      confirmedBy\n      confirmedAt\n    }\n    suggestedName\n    unagreedExplanations\n  }\n"): typeof import('./graphql').PatientLanguageFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientLanguage($patientId: Long!) {\n    patientLanguage(patientId: $patientId) {\n      ...PatientLanguageFields\n    }\n  }\n"): typeof import('./graphql').PatientLanguageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientLanguages($patientIds: [Long!]!) {\n    patientLanguages(patientIds: $patientIds) {\n      ...PatientLanguageFields\n    }\n  }\n"): typeof import('./graphql').PatientLanguagesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SavePatientName($id: Long, $patientId: Long!, $input: PatientNameInput!) {\n    savePatientName(id: $id, patientId: $patientId, input: $input) {\n      ...PatientLanguageFields\n    }\n  }\n"): typeof import('./graphql').SavePatientNameDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeletePatientName($id: Long!) {\n    deletePatientName(id: $id) {\n      ...PatientLanguageFields\n    }\n  }\n"): typeof import('./graphql').DeletePatientNameDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SimilarPatients($name: String!, $birthDate: Date) {\n    similarPatients(name: $name, birthDate: $birthDate) {\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          birthDate\n          address\n        }\n      }\n      matchedKind\n      matchedName\n      isSameBirthDate\n    }\n  }\n"): typeof import('./graphql').SimilarPatientsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AcceptInvitation($email: String!, $invitationCode: String!, $password: String!) {\n    acceptInvitation(email: $email, invitationCode: $invitationCode, password: $password)\n  }\n"): typeof import('./graphql').AcceptInvitationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ActivateAccount($email: String!, $otp: String!) {\n    activateAccount(email: $email, otp: $otp)\n  }\n"): typeof import('./graphql').ActivateAccountDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RequestPasswordReset($email: String!) {\n    requestPasswordReset(email: $email)\n  }\n"): typeof import('./graphql').RequestPasswordResetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ResetPassword($email: String!, $code: String!, $password: String!) {\n    resetPassword(email: $email, code: $code, password: $password)\n  }\n"): typeof import('./graphql').ResetPasswordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').MeasurementCategoriesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveMeasurement($patientId: Long!, $input: MeasurementInput!) {\n    saveMeasurement(patientId: $patientId, input: $input) {\n      recordedBy\n    }\n  }\n"): typeof import('./graphql').SaveMeasurementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMeasurement($id: Long!, $values: [MeasurementValueInput!]!, $recordedAt: DateTime) {\n    updateMeasurement(id: $id, values: $values, recordedAt: $recordedAt) {\n      recordedBy\n    }\n  }\n"): typeof import('./graphql').UpdateMeasurementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteMeasurement($id: Long!) {\n    deleteMeasurement(id: $id) {\n      recordedBy\n    }\n  }\n"): typeof import('./graphql').DeleteMeasurementDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MeasurementRevisions($id: Long!) {\n    measurementRevisions(measurementRecordId: $id) {\n      editedBy\n      revision {\n        id\n        editedAt\n        content\n      }\n    }\n  }\n"): typeof import('./graphql').MeasurementRevisionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MeasurementSheet($patientId: Long!, $categoryId: Long!) {\n    measurementSheet(patientId: $patientId, measurementCategoryId: $categoryId) {\n      items {\n        isVisible\n        item {\n          id\n          name\n          section\n          unit\n          description\n          inputType\n          decimalPlaces\n          isRequired\n          acceptsOutOfRange\n          aggregateMethod\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n        options {\n          label\n          score\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').MeasurementSheetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Measurements($patientId: Long!, $categoryId: Long!, $from: Date!, $to: Date!) {\n    measurements(patientId: $patientId, measurementCategoryId: $categoryId, from: $from, to: $to) {\n      recordedBy\n      updatedBy\n      record {\n        id\n        recordedAt\n        updatedAt\n      }\n      values {\n        measurementItemId\n        value\n        memo\n        abnormalFlag\n      }\n    }\n  }\n"): typeof import('./graphql').MeasurementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StayForMedicalCategory($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n      ward {\n        wardType\n      }\n    }\n  }\n"): typeof import('./graphql').StayForMedicalCategoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MedicalCategories($hospitalizationId: Long!) {\n    medicalCategories(hospitalizationId: $hospitalizationId) {\n      id\n      medicalCategory\n      targetCategory\n      startDate\n      endDate\n    }\n  }\n"): typeof import('./graphql').MedicalCategoriesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterMedicalCategory($hospitalizationId: Long!, $input: MedicalCategoryInput!) {\n    registerMedicalCategory(hospitalizationId: $hospitalizationId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterMedicalCategoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMedicalCategory($id: Long!, $input: MedicalCategoryInput!) {\n    updateMedicalCategory(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateMedicalCategoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetItemVisibility($patientId: Long!, $itemId: Long!, $isVisible: Boolean!) {\n    setMeasurementItemVisibility(patientId: $patientId, measurementItemId: $itemId, isVisible: $isVisible) {\n      isVisible\n    }\n  }\n"): typeof import('./graphql').SetItemVisibilityDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllergiesForOrder($patientId: Long!, $kind: OrderKind!) {\n    allergiesForOrder(patientId: $patientId, kind: $kind) {\n      category\n      isNone\n      isUnconfirmed\n      active {\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').AllergiesForOrderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PrescriptionSheet on PrescriptionSheet {\n    title\n    exchangeNumber\n    institutionName\n    institutionAddress\n    institutionPhoneNumber\n    patientName\n    patientBirthDate\n    patientAddress\n    doctorName\n    narcoticLicenseNumber\n    issuedOn\n    validUntil\n    refillCount\n    insurerNumber\n    insuranceSymbol\n    insuranceNumber\n    relationship\n    subsidies {\n      payerNumber\n      recipientNumber\n    }\n    lines\n    remarks\n  }\n"): typeof import('./graphql').PrescriptionSheetFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrescriptionIssues($orderId: Long!) {\n    prescriptionIssues(orderId: $orderId) {\n      id\n      issueType\n      registeredAt\n      status\n      exchangeNumber\n    }\n  }\n"): typeof import('./graphql').PrescriptionIssuesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrescriptionSheet($orderId: Long!) {\n    prescriptionSheet(orderId: $orderId) {\n      ...PrescriptionSheet\n    }\n  }\n"): typeof import('./graphql').PrescriptionSheetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation IssuePrescription($orderId: Long!, $issueType: ElectronicPrescriptionIssueType!) {\n    issuePrescription(orderId: $orderId, issueType: $issueType) {\n      notice\n      sheet {\n        ...PrescriptionSheet\n      }\n    }\n  }\n"): typeof import('./graphql').IssuePrescriptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AuthenticateWithHpki($pin: String!) {\n    authenticateWithHpki(pin: $pin)\n  }\n"): typeof import('./graphql').AuthenticateWithHpkiDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelPrescriptionIssue($id: Long!) {\n    cancelPrescriptionIssue(id: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').CancelPrescriptionIssueDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchMedicines($keyword: String!, $on: Date) {\n    searchMedicines(keyword: $keyword, on: $on) {\n      facilityMedicine {\n        id\n        name\n        unit\n        dosageForms\n        bloodKind\n      }\n      medicine {\n        isNarcotic\n        isSelfInjectable\n        maxDays\n      }\n    }\n  }\n"): typeof import('./graphql').SearchMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchPhysiologicalTests($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchPhysiologicalTests(keyword: $keyword, on: $on, setting: $setting) {\n      code\n      name\n      sectionCode\n      points\n      pointType\n      itemKind\n    }\n  }\n"): typeof import('./graphql').SearchPhysiologicalTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchAccountingItems($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    searchAccountingItems(keyword: $keyword, on: $on, setting: $setting) {\n      totalProcedures\n      procedures {\n        code\n        name\n        sectionCode\n        points\n        pointType\n        itemKind\n      }\n      medicines {\n        facilityMedicine {\n          id\n          name\n          unit\n        }\n        medicine {\n          code\n        }\n      }\n      equipment {\n        code\n        name\n        unit\n      }\n      nonInsuredServices {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').SearchAccountingItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchNationalMedicines($keyword: String!, $on: Date) {\n    searchNationalMedicines(keyword: $keyword, on: $on) {\n      code\n      name\n      unit\n      price\n      dosageForm\n    }\n  }\n"): typeof import('./graphql').SearchNationalMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchComments($keyword: String!) {\n    searchComments(keyword: $keyword) {\n      code\n      text\n      needsValue\n    }\n  }\n"): typeof import('./graphql').SearchCommentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderPrescription($header: OrderHeaderInput!, $input: PrescriptionInput!) {\n      orderPrescription(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderPrescriptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderInjection($header: OrderHeaderInput!, $input: InjectionInput!) {\n      orderInjection(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderInjectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderLabTests($header: OrderHeaderInput!, $input: LabTestOrderInput!) {\n      orderLabTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderLabTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderPhysiologicalTests($header: OrderHeaderInput!, $input: PhysiologicalOrderInput!) {\n      orderPhysiologicalTests(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderPhysiologicalTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderImaging($header: OrderHeaderInput!, $input: ImagingOrderInput!) {\n      orderImaging(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderImagingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderRehabilitation($header: OrderHeaderInput!, $input: RehabilitationInput!) {\n      orderRehabilitation(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderRehabilitationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderMeal($header: OrderHeaderInput!, $input: MealOrderInput!) {\n      orderMeal(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderMealDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation RequestAccounting($header: OrderHeaderInput!, $input: AccountingRequestInput!) {\n      requestAccounting(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').RequestAccountingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation OrderTransfusion($header: OrderHeaderInput!, $input: TransfusionInput!) {\n      orderTransfusion(header: $header, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').OrderTransfusionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangePrescription($id: Long!, $change: OrderChangeInput!, $input: PrescriptionInput!) {\n      changePrescription(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangePrescriptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeInjection($id: Long!, $change: OrderChangeInput!, $input: InjectionInput!) {\n      changeInjection(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeInjectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeLabTests($id: Long!, $change: OrderChangeInput!, $input: LabTestOrderInput!) {\n      changeLabTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeLabTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangePhysiologicalTests($id: Long!, $change: OrderChangeInput!, $input: PhysiologicalOrderInput!) {\n      changePhysiologicalTests(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangePhysiologicalTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeImaging($id: Long!, $change: OrderChangeInput!, $input: ImagingOrderInput!) {\n      changeImaging(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeImagingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeMeal($id: Long!, $change: OrderChangeInput!, $input: MealOrderInput!) {\n      changeMeal(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeMealDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeAccountingRequest($id: Long!, $change: OrderChangeInput!, $input: AccountingRequestInput!) {\n      changeAccountingRequest(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeAccountingRequestDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n    mutation ChangeTransfusion($id: Long!, $change: OrderChangeInput!, $input: TransfusionInput!) {\n      changeTransfusion(id: $id, change: $change, input: $input) {\n        doctorName\n      }\n    }\n  "): typeof import('./graphql').ChangeTransfusionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateRehabilitation($orderId: Long!, $startDate: Date!, $note: String, $input: RehabilitationInput!) {\n    updateRehabilitation(orderId: $orderId, startDate: $startDate, note: $note, input: $input) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').UpdateRehabilitationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmOrderCancellation($id: Long!) {\n    confirmOrderCancellation(id: $id) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').ConfirmOrderCancellationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation JudgeOtcSimilar($orderRpItemId: Long!, $input: OtcJudgementInput!) {\n    judgeOtcSimilar(orderRpItemId: $orderRpItemId, input: $input) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').JudgeOtcSimilarDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StandardRehabilitationLimit(\n    $diseaseCategory: RehabilitationOrderDetailDiseaseCategory!\n    $startDateForLimit: Date!\n  ) {\n    standardRehabilitationLimit(diseaseCategory: $diseaseCategory, startDateForLimit: $startDateForLimit)\n  }\n"): typeof import('./graphql').StandardRehabilitationLimitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OrderMasters($on: Date!, $patientId: Long!, $hasPatient: Boolean!, $needsBlood: Boolean!) {\n    labTests(on: $on, onlyOrderable: true) {\n      id\n      name\n      resultCategory\n    }\n    imagingDevices(on: $on) {\n      id\n      name\n      method\n    }\n    imagingOptions(on: $on) {\n      id\n      kind\n      name\n      method\n      hasLaterality\n    }\n    mealItems(on: $on) {\n      id\n      category\n      name\n    }\n    patientDiseases(patientId: $patientId) @include(if: $hasPatient) {\n      disease {\n        id\n        displayName\n        endDate\n      }\n    }\n    transfusionReadiness(patientId: $patientId) @include(if: $hasPatient) {\n      consentFiles {\n        id\n        title\n      }\n    }\n    facilityMedicines(on: $on) @include(if: $needsBlood) {\n      facilityMedicine {\n        id\n        name\n        bloodKind\n      }\n    }\n  }\n"): typeof import('./graphql').OrderMastersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelOrder($id: Long!, $reason: String!) {\n    cancelOrder(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').CancelOrderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DiscontinueOrder($id: Long!, $from: Date!, $rpNumber: Int, $reason: String) {\n    discontinueOrder(id: $id, from: $from, rpNumber: $rpNumber, reason: $reason) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').DiscontinueOrderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DecideOrderDate($id: Long!, $date: Date!) {\n    decideOrderDate(id: $id, date: $date) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').DecideOrderDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OrderHistory($orderId: Long!) {\n    orderHistory(orderId: $orderId) {\n      changedAt\n      changedBy\n      status\n      reason\n      changes\n    }\n  }\n"): typeof import('./graphql').OrderHistoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RpFields on RpView {\n    usageName\n    rp {\n      id\n      rpNumber\n      dosageForm\n      prescriptionType\n      dispensing\n      dosageUsageId\n      usageNote\n      isAsNeeded\n      days\n      repeatCount\n      intervalDays\n      isExcludedFromPolypharmacy\n      dispensingInstruction\n      bodySite\n      excessReason\n      injectionTechnique\n      infusionRate\n      isSlidingScale\n      discontinuedFrom\n    }\n    timings {\n      scheduledTime\n      timing\n    }\n    items {\n      code\n      name\n      isNarcotic\n      item {\n        id\n        facilityMedicineId\n        equipmentMasterId\n        dose\n        unit\n        billingQuantity\n        isBroughtIn\n        isWardStock\n        genericSubstitution\n        noSubstitutionReason\n        selectedTreatmentReason\n        comment\n        isCommentPrinted\n      }\n      otcSimilarJudgement {\n        result\n        exemptReason\n        evidence\n        useStartedOn\n      }\n    }\n  }\n"): typeof import('./graphql').RpFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment OrderContentFields on OrderContent {\n    __typename\n    ... on Prescription {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on Injection {\n      rps {\n        ...RpFields\n      }\n    }\n    ... on LabTestContent {\n      tests: items {\n        item {\n          isUrgent\n        }\n        labTest {\n          id\n          name\n        }\n      }\n    }\n    ... on PhysiologicalContent {\n      procedures: items {\n        item {\n          comment\n        }\n        procedure {\n          code\n          name\n        }\n      }\n    }\n    ... on ImagingContent {\n      imaging: detail {\n        imagingDeviceId\n        modality\n        bodyPartOptionId\n        bodyPart\n        laterality\n        directions\n        imageCount\n        condition\n        contrastMethod\n        contrastMedicineId\n        contrastQuantity\n        supplement\n      }\n      contrastMedicine {\n        id\n        name\n        unit\n      }\n    }\n    ... on RehabilitationContent {\n      rehabilitation: detail {\n        diseaseCategory\n        patientDiseaseId\n        startReason\n        startDateForLimit\n        hasPt\n        hasOt\n        hasSt\n        ptContent\n        otContent\n        stContent\n        complication\n        contraindication\n        goal\n        location\n        planEvaluatedOn\n        additionTarget\n        additionStartReason\n        additionStartDate\n        earlyAdditionAdmissionDate\n        previousAdmissionDate\n        isTransferredIn\n      }\n      disease {\n        displayName\n      }\n      acutePeriods {\n        state\n        isSuspected\n        startedOn\n        endedOn\n      }\n      additionPeriods {\n        addition\n        to\n      }\n    }\n    ... on MealContent {\n      meal: detail {\n        startTiming\n        endTiming\n        dietItemId\n        specialDietKind\n        specialDietDisease\n        isOnlyTubeProduct\n        stapleItemId\n        sideItemId\n        tubeItemId\n        drinkItemId\n        caution\n      }\n      diet {\n        name\n      }\n      staple {\n        name\n      }\n      side {\n        name\n      }\n      tube {\n        name\n      }\n      drink {\n        name\n      }\n    }\n    ... on AccountingRequestContent {\n      undecided {\n        sectionCode\n        name\n        choiceValues\n        quantity\n        note\n      }\n      requests: items {\n        code\n        name\n        item {\n          medicalProcedureMasterId\n          facilityMedicineId\n          equipmentMasterId\n          nonInsuredServiceId\n          quantity\n          minutes\n          note\n        }\n      }\n    }\n    ... on TransfusionContent {\n      transfusion: detail {\n        facilityMedicineId\n        product\n        units\n        scheduledTime\n        bloodTypeConfirmed\n        consentFileId\n        emergencyReason\n      }\n      bags\n      medicine {\n        unit\n      }\n    }\n  }\n"): typeof import('./graphql').OrderContentFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment OrderFields on OrderView {\n    createdByName\n    doctorName\n    order {\n      id\n      kind\n      scope\n      status\n      sessionId\n      hospitalizationId\n      patientId\n      doctorId\n      createdBy\n      startDate\n      endDate\n      note\n      refillCount\n      insuranceCombinationId\n    }\n    content {\n      ...OrderContentFields\n    }\n  }\n"): typeof import('./graphql').OrderFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OtcSimilarCheck($patientId: Long!, $medicineIds: [Long!]!, $isInpatient: Boolean!, $on: Date!) {\n    otcSimilarCheck(patientId: $patientId, facilityMedicineIds: $medicineIds, isInpatient: $isInpatient, on: $on) {\n      automaticReason\n      pregnancyNotice\n      pregnancyAnswer {\n        answeredOn\n        pregnancy\n        isLactating\n        method\n      }\n      medicines {\n        facilityMedicineId\n        suggestedResult\n        usedSince\n        longTermFrom\n        master {\n          isExemptForPregnancy\n          isExemptForLactation\n          longTermCondition\n        }\n        exemptIndications {\n          indication\n        }\n        previous {\n          prescribedOn\n          judgement {\n            result\n            exemptReason\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').OtcSimilarCheckDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientOrders($patientId: Long!, $kind: OrderKind, $after: Long) {\n    patientOrders(patientId: $patientId, kind: $kind, includesCancelled: true, after: $after) {\n      hasMoreEnded\n      activeOrders {\n        ...OrderFields\n      }\n      endedOrders {\n        ...OrderFields\n      }\n    }\n  }\n"): typeof import('./graphql').PatientOrdersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordPregnancyAnswer($patientId: Long!, $input: PregnancyAnswerInput!) {\n    recordPregnancyAnswer(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RecordPregnancyAnswerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrescriptionSettings($on: Date!) {\n    dosageUsages(on: $on) {\n      id\n      name\n      isAsNeeded\n    }\n    hospitalSettings {\n      medicalInstitution {\n        isRefillEnabled\n      }\n    }\n  }\n"): typeof import('./graphql').PrescriptionSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrescriptionDefaults($hospitalizationId: Long!) {\n    prescriptionDefaults(hospitalizationId: $hospitalizationId) {\n      prescriptionType\n      startDate\n      days\n    }\n  }\n"): typeof import('./graphql').PrescriptionDefaultsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ProcedureChoices($sectionCode: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {\n    procedureChoices(sectionCode: $sectionCode, on: $on, setting: $setting) {\n      values {\n        name\n        options\n      }\n      procedures {\n        code\n        name\n        points\n        itemKind\n        choiceCondition\n      }\n    }\n  }\n"): typeof import('./graphql').ProcedureChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SessionOrders($sessionId: Long!) {\n    orders(sessionId: $sessionId) {\n      ...OrderFields\n    }\n  }\n"): typeof import('./graphql').SessionOrdersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OrderSetChoices($patientId: Long!, $on: Date!) {\n    orderSets(patientId: $patientId, on: $on) {\n      orderSet {\n        id\n        kind\n        name\n        orderSetFolderId\n      }\n      items {\n        itemKind\n      }\n    }\n    orderSetFolders {\n      id\n      name\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').OrderSetChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExpandedSet($id: Long!, $patientId: Long!, $startDate: Date!) {\n    expandOrderSet(orderSetId: $id, patientId: $patientId, startDate: $startDate) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n"): typeof import('./graphql').ExpandedSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ApplyOrderSet($id: Long!, $header: OrderHeaderInput!, $items: [OrderSetItemInput!]!, $documentTypeId: Long) {\n    applyOrderSet(orderSetId: $id, header: $header, items: $items, clinicalDocumentTypeId: $documentTypeId) {\n      orders {\n        doctorName\n      }\n    }\n  }\n"): typeof import('./graphql').ApplyOrderSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PatientAlerts on PatientAlerts {\n    allergyNames\n    hasInfection\n  }\n"): typeof import('./graphql').PatientAlertsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientInfections($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      infections {\n        id\n        name\n        isSuspected\n        startedOn\n        endedOn\n      }\n    }\n  }\n"): typeof import('./graphql').PatientInfectionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeBurdenRate($id: Long!, $burdenRate: Int!, $effectiveFrom: Date!) {\n    changeBurdenRate(id: $id, burdenRate: $burdenRate, effectiveFrom: $effectiveFrom) {\n      warnings\n    }\n  }\n"): typeof import('./graphql').ChangeBurdenRateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordOtherPayment($patientSubsidyId: Long!, $amount: Decimal!, $paidOn: Date!) {\n    recordOtherInstitutionPayment(patientSubsidyId: $patientSubsidyId, amount: $amount, paidOn: $paidOn) {\n      id\n    }\n  }\n"): typeof import('./graphql').RecordOtherPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveOtherPayment($id: Long!) {\n    removeOtherInstitutionPayment(id: $id)\n  }\n"): typeof import('./graphql').RemoveOtherPaymentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAllergy($patientId: Long!, $input: AllergyInput!) {\n    registerPatientAllergy(patientId: $patientId, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterAllergyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateAllergy($id: Long!, $input: AllergyInput!) {\n    updatePatientAllergy(id: $id, input: $input) {\n      allergies {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateAllergyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteAllergy($id: Long!) {\n    deletePatientAllergy(id: $id) {\n      allergies {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').DeleteAllergyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterInfection($patientId: Long!, $input: InfectionInput!) {\n    registerPatientInfection(patientId: $patientId, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterInfectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateInfection($id: Long!, $input: InfectionInput!) {\n    updatePatientInfection(id: $id, input: $input) {\n      infections {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateInfectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteInfection($id: Long!) {\n    deletePatientInfection(id: $id) {\n      infections {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').DeleteInfectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientPrecautions($patientId: Long!) {\n    patientPrecautions(patientId: $patientId) {\n      allergies {\n        id\n        category\n        name\n        medicineCode\n        startedOn\n        endedOn\n      }\n      infections {\n        id\n        name\n        isSuspected\n        isDisclosed\n        startedOn\n        endedOn\n      }\n      statuses {\n        category\n        isNone\n        isUnconfirmed\n        lastRecordedBy\n        lastRecord {\n          id\n          kind\n          recordedAt\n          recordedBy\n        }\n        active {\n          name\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PatientPrecautionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmAllergies($patientId: Long!, $category: PatientAllergyCategory!) {\n    confirmAllergies(patientId: $patientId, category: $category) {\n      statuses {\n        category\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmAllergiesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelAllergyConfirmation($id: Long!) {\n    cancelAllergyConfirmation(id: $id) {\n      statuses {\n        category\n      }\n    }\n  }\n"): typeof import('./graphql').CancelAllergyConfirmationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterHealthInsurance($patientId: Long!, $input: HealthInsuranceInput!) {\n    registerHealthInsurance(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n"): typeof import('./graphql').RegisterHealthInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateHealthInsurance($id: Long!, $input: HealthInsuranceInput!) {\n    updateHealthInsurance(id: $id, input: $input) {\n      warnings\n    }\n  }\n"): typeof import('./graphql').UpdateHealthInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAccidentInsurance($patientId: Long!, $input: AccidentInsuranceInput!) {\n    registerAccidentInsurance(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterAccidentInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateAccidentInsurance($id: Long!, $input: AccidentInsuranceInput!) {\n    updateAccidentInsurance(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateAccidentInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveAccidentInsurance($id: Long!) {\n    removeAccidentInsurance(id: $id)\n  }\n"): typeof import('./graphql').RemoveAccidentInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPatientSubsidy($patientId: Long!, $input: PatientSubsidyInput!) {\n    registerPatientSubsidy(patientId: $patientId, input: $input) {\n      warnings\n    }\n  }\n"): typeof import('./graphql').RegisterPatientSubsidyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdatePatientSubsidy($id: Long!, $input: PatientSubsidyInput!) {\n    updatePatientSubsidy(id: $id, input: $input) {\n      warnings\n    }\n  }\n"): typeof import('./graphql').UpdatePatientSubsidyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveCeilingAmount($patientId: Long!, $id: Long, $input: CeilingAmountInput!) {\n    saveCeilingAmount(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveCeilingAmountDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveBurdenExemption($patientId: Long!, $id: Long, $input: BurdenExemptionInput!) {\n    saveBurdenExemption(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveBurdenExemptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveCareInsurance($patientId: Long!, $id: Long, $input: CareInsuranceInput!) {\n    saveCareInsurance(patientId: $patientId, id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').SaveCareInsuranceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DefaultBurdenRate(\n    $patientId: Long!\n    $insuranceSystem: PatientHealthInsuranceInsuranceSystem!\n    $validFrom: Date!\n  ) {\n    defaultBurdenRate(patientId: $patientId, insuranceSystem: $insuranceSystem, validFrom: $validFrom)\n  }\n"): typeof import('./graphql').DefaultBurdenRateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PublicSubsidyChoices($on: Date!) {\n    publicSubsidies(on: $on) {\n      subsidy {\n        id\n        lawNumber\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').PublicSubsidyChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query LaborOffices($name: String!) {\n    laborOffices(name: $name) {\n      code\n      bureauCode\n      name\n    }\n  }\n"): typeof import('./graphql').LaborOfficesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientCoverage($patientId: Long!) {\n    patientInsurances(patientId: $patientId) {\n      notices\n      healthInsurances {\n        isClaimable\n        warnings\n        insurance {\n          id\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          burdenRate\n          validFrom\n          validTo\n        }\n      }\n      accidentInsurances {\n        id\n        kind\n        accidentType\n        laborInsuranceNumber\n        injuredOn\n        businessName\n        businessAddress\n        laborOffice\n        memo\n      }\n    }\n    patientSubsidies(patientId: $patientId) {\n      warnings\n      subsidy {\n        name\n        lawNumber\n        isCeilingManaged\n      }\n      patientSubsidy {\n        id\n        publicSubsidyId\n        payerNumber\n        recipientNumber\n        incomeCategory\n        ceilingAmount\n        validFrom\n        validTo\n      }\n      otherInstitutionPayments {\n        id\n        amount\n        paidOn\n      }\n    }\n    patientLimits(patientId: $patientId) {\n      isBurdenZero\n      ceilingAmounts {\n        id\n        incomeCategory\n        isMultipleApplicable\n        isLongTerm\n        highCostCount\n        validFrom\n        validTo\n      }\n      burdenExemptions {\n        id\n        kind\n        validFrom\n        validTo\n      }\n      careInsurances {\n        id\n        careLevel\n        certificationStatus\n        validFrom\n        validTo\n      }\n    }\n    insuranceCombinations(patientId: $patientId) {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').PatientCoverageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Encounters($patientId: Long!, $today: Date!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n      }\n      doctor {\n        id\n      }\n      ward {\n        name\n      }\n    }\n    sessions(on: $today, patientId: $patientId) {\n      session {\n        id\n        status\n        doctorId\n      }\n    }\n    patientSessions(patientId: $patientId, limit: 1) {\n      sessions {\n        session {\n          id\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').EncountersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PatientBasics on Patient {\n    id\n    patientNumber\n    name\n    kana\n    formerName\n    birthDate\n    sex\n    postalCode\n    address\n    phoneNumber\n    note\n    isTest\n    diedAt\n  }\n"): typeof import('./graphql').PatientBasicsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPatient($input: PatientInput!) {\n    registerPatient(input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterPatientDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdatePatient($id: Long!, $input: PatientInput!) {\n    updatePatient(id: $id, input: $input) {\n      patient {\n        ...PatientBasics\n      }\n    }\n  }\n"): typeof import('./graphql').UpdatePatientDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NextPatientNumber {\n    nextPatientNumber\n  }\n"): typeof import('./graphql').NextPatientNumberDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientChoices($search: String!) {\n    patients(search: $search, limit: 8) {\n      age\n      hasSameName\n      patient {\n        id\n        patientNumber\n        name\n        kana\n        sex\n        birthDate\n        address\n      }\n    }\n  }\n"): typeof import('./graphql').PatientChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientCandidates($search: String!) {\n    patientCandidates(search: $search) {\n      total\n      rows {\n        lastVisitedOn\n        todayVisitPurposes\n        isInHospital\n        patient {\n          age\n          patient {\n            id\n            patientNumber\n            name\n            kana\n            sex\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PatientCandidatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientList($category: PatientListCategory!, $search: String!, $doctorId: Long, $wardId: Long, $limit: Int!) {\n    patientList(category: $category, search: $search, doctorId: $doctorId, wardId: $wardId, limit: $limit) {\n      lastVisitedOn\n      patient {\n        age\n        hasSameName\n        alerts {\n          ...PatientAlerts\n        }\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n          note\n        }\n      }\n      hospitalization {\n        dayNumber\n        hospitalization {\n          status\n          admittedOn\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n        location {\n          bedPosition\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PatientListDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientCounts($search: String!, $doctorId: Long, $wardId: Long) {\n    patientListCounts(search: $search, doctorId: $doctorId, wardId: $wardId) {\n      category\n      count\n    }\n  }\n"): typeof import('./graphql').PatientCountsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PriorStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        feeStartDate\n        priorDays\n      }\n    }\n    priorHospitalizations(patientId: $patientId) {\n      id\n      institutionName\n      institutionCode\n      admittedOn\n      dischargedOn\n      diseaseName\n      feeKind\n      source\n      isSpecialRelation\n      selectiveDays\n    }\n  }\n"): typeof import('./graphql').PriorStaysDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StartDateProposal($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    proposeStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      basis\n      feeStartDate\n      priorDays\n      reason\n    }\n  }\n"): typeof import('./graphql').StartDateProposalDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPriorStay($patientId: Long!, $input: PriorHospitalizationInput!) {\n    registerPriorHospitalization(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterPriorStayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdatePriorStay($id: Long!, $input: PriorHospitalizationInput!) {\n    updatePriorHospitalization(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdatePriorStayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemovePriorStay($id: Long!) {\n    removePriorHospitalization(id: $id)\n  }\n"): typeof import('./graphql').RemovePriorStayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmStartDate($hospitalizationId: Long!, $facts: StartDateFactsInput) {\n    confirmStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {\n      hospitalization {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmStartDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InsuranceConfirmations($patientId: Long!) {\n    insuranceConfirmations(patientId: $patientId) {\n      id\n      targetKind\n      method\n      confirmedAt\n      confirmedBy\n    }\n  }\n"): typeof import('./graphql').InsuranceConfirmationsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientVisits($patientId: Long!, $after: SessionPositionInput) {\n    patientSessions(patientId: $patientId, after: $after) {\n      hasMore\n      sessions {\n        hasRecord\n        session {\n          id\n          scheduledAt\n          status\n        }\n        visitPurpose {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PatientVisitsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MissingQualification($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        address\n        phoneNumber\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      canConfirmOrally\n      itemsToConfirm\n      registeredInsurances {\n        id\n        insuranceSystem\n        burdenRate\n        validFrom\n        validTo\n      }\n    }\n  }\n"): typeof import('./graphql').MissingQualificationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeclareQualification($patientId: Long!, $input: QualificationDeclarationInput!) {\n    declareQualification(patientId: $patientId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').DeclareQualificationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateDeclaration($id: Long!, $input: QualificationDeclarationInput!) {\n    updateQualificationDeclaration(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateDeclarationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment QualificationAnswer on QualificationResult {\n    message\n    check {\n      id\n      result\n      appliedAt\n    }\n    qualification {\n      name\n      kana\n      birthDate\n      sex\n      isUncommissioned\n    }\n    patient {\n      id\n      name\n      patientNumber\n    }\n    differences {\n      item\n      registered\n      fetched\n    }\n  }\n"): typeof import('./graphql').QualificationAnswerFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PlaceCard($qualification: QualificationInput!) {\n    placeSimulatedCard(qualification: $qualification)\n  }\n"): typeof import('./graphql').PlaceCardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CheckByCard {\n    checkQualificationByCard {\n      ...QualificationAnswer\n    }\n  }\n"): typeof import('./graphql').CheckByCardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CheckByNumber($inquiry: QualificationInquiryInput!) {\n    checkQualificationByNumber(inquiry: $inquiry) {\n      ...QualificationAnswer\n    }\n  }\n"): typeof import('./graphql').CheckByNumberDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation LinkCheck($checkId: Long!, $patientId: Long!) {\n    linkQualificationCheck(checkId: $checkId, patientId: $patientId) {\n      ...QualificationAnswer\n    }\n  }\n"): typeof import('./graphql').LinkCheckDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ApplyQualification($checkId: Long!) {\n    applyQualification(checkId: $checkId) {\n      id\n    }\n  }\n"): typeof import('./graphql').ApplyQualificationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterSession($patientId: Long!, $input: SessionInput!) {\n    registerSession(patientId: $patientId, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterSessionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateSession($id: Long!, $input: SessionInput!) {\n    updateSession(id: $id, input: $input) {\n      session {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateSessionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SameDaySessions($on: Date!, $patientId: Long!) {\n    sessions(on: $on, patientId: $patientId) {\n      session {\n        id\n        status\n        scheduledAt\n      }\n      visitPurpose {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').SameDaySessionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelSession($id: Long!) {\n    cancelSession(id: $id)\n  }\n"): typeof import('./graphql').CancelSessionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query QualificationState($patientId: Long!, $yearMonth: String!) {\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n        }\n      }\n    }\n    missingQualification(patientId: $patientId) {\n      openDeclarations {\n        ...Declaration\n      }\n    }\n    unverifiedClaim(patientId: $patientId, yearMonth: $yearMonth) {\n      kind\n      insurerNumber\n      symbol\n      number\n      remarks\n      missingItems\n      insurance {\n        id\n      }\n    }\n  }\n\n  fragment Declaration on QualificationDeclaration {\n    id\n    isOral\n    content\n    insuranceKind\n    insurerName\n    employerName\n    address\n    phone\n    contactedOn\n    claimInsuranceId\n  }\n"): typeof import('./graphql').QualificationStateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmManually($patientId: Long!) {\n    confirmInsuranceManually(patientId: $patientId, targetKind: \"保険証\") {\n      id\n    }\n  }\n"): typeof import('./graphql').ConfirmManuallyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Sessions($on: Date!, $doctorId: Long) {\n    sessions(on: $on, doctorId: $doctorId) {\n      ...SessionRow\n    }\n  }\n\n  fragment SessionRow on SessionView {\n    session {\n      id\n      status\n      scheduledAt\n      patientMemo\n      countsAsVisitDay\n    }\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n      birthDate\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    visitPurpose {\n      id\n      name\n    }\n    doctor {\n      id\n      name\n    }\n    qualification {\n      insuranceConfirmedAt\n      hasOpenDeclaration\n      lastCheck {\n        checkedAt\n        method\n        result\n      }\n    }\n  }\n"): typeof import('./graphql').SessionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CardOwner($patientId: Long!) {\n    patient(id: $patientId) {\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n    }\n    patientInsurances(patientId: $patientId) {\n      current {\n        burdenRate\n        insurance {\n          insuranceSystem\n          insurerNumber\n          symbol\n          number\n          relationship\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').CardOwnerDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterUnverified($patientId: Long!, $yearMonth: String!, $input: UnverifiedInsuranceInput!) {\n    registerUnverifiedInsurance(patientId: $patientId, yearMonth: $yearMonth, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterUnverifiedDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment DraftFields on AiDraftView {\n    notice\n    madeBy\n    draft {\n      id\n      kind\n      draft\n      transcript\n    }\n    vitals {\n      name\n      value\n    }\n  }\n"): typeof import('./graphql').DraftFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateAiDraft($id: Long!, $draft: String!, $vitals: [HeardVitalInput!]) {\n    updateAiDraft(id: $id, draft: $draft, vitals: $vitals) {\n      notice\n    }\n  }\n"): typeof import('./graphql').UpdateAiDraftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmAiDraft($id: Long!, $input: ConfirmDraftInput!) {\n    confirmAiDraft(id: $id, input: $input) {\n      confirmedBy\n    }\n  }\n"): typeof import('./graphql').ConfirmAiDraftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DiscardAiDraft($id: Long!) {\n    discardAiDraft(id: $id) {\n      notice\n    }\n  }\n"): typeof import('./graphql').DiscardAiDraftDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RecordChoices {\n    clinicalDocumentTypes {\n      id\n      name\n    }\n    recordTemplates {\n      id\n      name\n      content\n      clinicalDocumentTypeId\n    }\n  }\n"): typeof import('./graphql').RecordChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddInpatientRecord($hospitalizationId: Long!, $input: InpatientRecordInput!) {\n    addInpatientRecord(hospitalizationId: $hospitalizationId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').AddInpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateInpatientRecord($id: Long!, $input: InpatientRecordInput!) {\n    updateInpatientRecord(id: $id, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateInpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NursingPlans($patientId: Long!) {\n    nursingPlans(patientId: $patientId) {\n      plan {\n        id\n        plan\n        startedAt\n        endedAt\n        endReason\n      }\n      problem {\n        ...ProblemName\n      }\n    }\n  }\n\n  fragment ProblemName on NursingProblem {\n    id\n    largeItem\n    middleItem\n    smallItem\n  }\n"): typeof import('./graphql').NursingPlansDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NursingProblems {\n    nursingProblems {\n      ...ProblemName\n      template\n    }\n  }\n"): typeof import('./graphql').NursingProblemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterNursingPlan($patientId: Long!, $input: NursingPlanInput!) {\n    registerNursingPlan(patientId: $patientId, input: $input) {\n      plan {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterNursingPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateNursingPlan($id: Long!, $plan: String!) {\n    updateNursingPlan(id: $id, plan: $plan) {\n      plan {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateNursingPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndNursingPlan($id: Long!, $endedAt: DateTime!, $reason: String!) {\n    endNursingPlan(id: $id, endedAt: $endedAt, reason: $reason) {\n      plan {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').EndNursingPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InpatientRecords($hospitalizationId: Long!) {\n    inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {\n      aiConfirmedBy\n      author {\n        name\n      }\n      type {\n        id\n        name\n      }\n      record {\n        ...RecordDocument\n        format\n        hospitalizationId\n      }\n    }\n  }\n"): typeof import('./graphql').InpatientRecordsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {\n    outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {\n      record {\n        ...RecordDocument\n      }\n    }\n    pastOutpatientRecords(sessionId: $sessionId, before: $before) {\n      ...RecordDocument\n    }\n  }\n"): typeof import('./graphql').OutpatientRecordsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DraftFromRecording($patientId: Long!, $kind: AiDraftKind!, $keys: [String!]!) {\n    draftFromRecording(patientId: $patientId, kind: $kind, recordingKeys: $keys) {\n      ...DraftFields\n    }\n  }\n"): typeof import('./graphql').DraftFromRecordingDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteInpatientRecord($id: Long!) {\n    deleteInpatientRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').DeleteInpatientRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReopenNursingPlan($id: Long!) {\n    reopenNursingPlan(id: $id) {\n      plan {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ReopenNursingPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteRehabilitationRecord($id: Long!) {\n    deleteRehabilitationRecord(id: $id) {\n      record {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').DeleteRehabilitationRecordDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RehabilitationProgress($orderId: Long!) {\n    rehabilitationProgress(orderId: $orderId) {\n      order {\n        order {\n          id\n        }\n      }\n      remainingDays\n      earlyAdditionRemainingDays\n      records {\n        notice\n        therapistName\n        procedure {\n          name\n        }\n        record {\n          id\n          startedAt\n          endedAt\n          units\n          content\n          isDeleted\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').RehabilitationProgressDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RecordRehabilitation($orderId: Long!, $input: RehabilitationRecordInput!) {\n    recordRehabilitation(orderId: $orderId, input: $input) {\n      record {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RecordRehabilitationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DocumentRevisions($documentId: Long!) {\n    documentRevisions(clinicalDocumentId: $documentId) {\n      editedBy {\n        name\n      }\n      revision {\n        id\n        content\n        editedAt\n      }\n    }\n  }\n"): typeof import('./graphql').DocumentRevisionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DraftSummary($patientId: Long!, $kind: AiDraftKind!, $from: Date!, $to: Date!) {\n    draftSummary(patientId: $patientId, kind: $kind, from: $from, to: $to) {\n      ...DraftFields\n    }\n  }\n"): typeof import('./graphql').DraftSummaryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AcceptOrders($ids: [Long!]!) {\n    acceptOrders(ids: $ids) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').AcceptOrdersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ApproveAll($orderIds: [Long!]!, $confirmationRequestIds: [Long!]!) {\n    approveAll(orderIds: $orderIds, confirmationRequestIds: $confirmationRequestIds) {\n      orders\n      confirmations\n    }\n  }\n"): typeof import('./graphql').ApproveAllDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DiscardChange($id: Long!) {\n    decideConfirmation(id: $id, isApproved: false) {\n      id\n    }\n  }\n"): typeof import('./graphql').DiscardChangeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query InjectionLabelPreview($patientId: Long!, $date: Date!) {\n    labelPreview(kind: \"注射ラベル\", patientId: $patientId, date: $date) {\n      isAlreadyPrinted\n      task {\n        task {\n          id\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').InjectionLabelPreviewDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PrintInjectionLabels($patientId: Long!, $date: Date!, $taskIds: [Long!]!) {\n    printLabels(kind: \"注射ラベル\", patientId: $patientId, date: $date, taskIds: $taskIds) {\n      label {\n        id\n        code\n      }\n      patient {\n        ...RequestPatient\n      }\n      task {\n        wardName\n        roomName\n        task {\n          ...TaskFields\n        }\n        rp {\n          ...RpFields\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PrintInjectionLabelsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RequestOrderCorrection($id: Long!, $reason: String!) {\n    requestOrderCorrection(id: $id, reason: $reason) {\n      doctorName\n    }\n  }\n"): typeof import('./graphql').RequestOrderCorrectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RequestOrderRevision($id: Long!, $reason: String!) {\n    requestOrderRevision(orderId: $id, reason: $reason) {\n      wardName\n    }\n  }\n"): typeof import('./graphql').RequestOrderRevisionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReceiveAtDepartment($orderId: Long!) {\n    receiveAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n"): typeof import('./graphql').ReceiveAtDepartmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PerformAtDepartment($orderId: Long!) {\n    performAtDepartment(orderId: $orderId) {\n      wardName\n    }\n  }\n"): typeof import('./graphql').PerformAtDepartmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelDepartmentReception($orderId: Long!, $reason: String) {\n    cancelDepartmentReception(orderId: $orderId, reason: $reason) {\n      wardName\n    }\n  }\n"): typeof import('./graphql').CancelDepartmentReceptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RequestPatient on Patient {\n    id\n    patientNumber\n    name\n  }\n"): typeof import('./graphql').RequestPatientFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment DepartmentOrderFields on DepartmentOrderView {\n    wardName\n    roomName\n    receivedByName\n    performedByName\n    patient {\n      ...RequestPatient\n    }\n    alerts {\n      ...PatientAlerts\n    }\n    reception {\n      status\n      receivedAt\n      performedAt\n    }\n    order {\n      ...OrderFields\n    }\n  }\n"): typeof import('./graphql').DepartmentOrderFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Requests($date: Date!) {\n    orderRequests(statuses: [\"未承認\", \"取消未承認\", \"未受諾\", \"準備中\", \"取消済\"]) {\n      wardName\n      roomName\n      changes\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      request {\n        ...OrderFields\n      }\n      previous {\n        ...OrderFields\n      }\n    }\n    confirmationRequests(status: \"未確認\") {\n      id\n      doctorId\n      requestedByName\n      editedAt\n      scope\n      currentContent\n      previousContent\n      diseaseName\n      diseaseStartDate\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n    }\n    laboratory: departmentOrders(department: \"検査\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    radiology: departmentOrders(department: \"放射\", date: $date) {\n      ...DepartmentOrderFields\n    }\n    accidentCertificatesToConfirm {\n      patient {\n        ...RequestPatient\n      }\n      accident {\n        id\n        accidentDate\n      }\n      certificate {\n        certificate {\n          id\n          doctorId\n          periodStart\n          periodEnd\n          course\n        }\n      }\n    }\n    scheduledTasks(from: $date) {\n      status\n      performerName\n      wardName\n      roomName\n      patient {\n        ...RequestPatient\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      order {\n        doctorId\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n    }\n  }\n"): typeof import('./graphql').RequestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WorkCounts($statuses: [OrderStatus!], $kinds: [OrderKind!], $doctorId: Long, $isDoctor: Boolean!) {\n    orderRequests(statuses: $statuses, kinds: $kinds, doctorId: $doctorId) {\n      request {\n        order {\n          id\n          status\n        }\n      }\n    }\n    confirmationRequests(doctorId: $doctorId, status: \"未確認\") @include(if: $isDoctor) {\n      currentContent\n      diseaseName\n    }\n    accidentCertificatesToConfirm @include(if: $isDoctor) {\n      certificate {\n        certificate {\n          id\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WorkCountsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccidentFeeItems {\n    accidentFeeItems(includesAll: true) {\n      id\n      code\n      name\n      appliesTo\n      valueType\n      value\n      isUpperLimit\n      statementColumn\n      usesTechnicalRate\n      categoryCode\n      replacesSectionCode\n      maxDays\n      maxTimes\n      basis\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AccidentFeeItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAccidentFeeItem($input: AccidentFeeItemInput!) {\n    registerAccidentFeeItem(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterAccidentFeeItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeAccidentFeeItem($id: Long!, $effectiveFrom: Date!, $input: AccidentFeeItemInput!) {\n    changeAccidentFeeItem(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeAccidentFeeItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndAccidentFeeItem($id: Long!, $lastDay: Date!) {\n    endAccidentFeeItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndAccidentFeeItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AutoLiabilityStandards {\n    autoLiabilityStandards {\n      standard {\n        id\n        method\n        technicalUnitPrice\n        medicineUnitPrice\n        technicalRatePercent\n        certificateServiceId\n        statementServiceId\n        residualCertificateServiceId\n        validFrom\n        validTo\n      }\n      certificateService {\n        name\n        priceWithTax\n      }\n      statementService {\n        name\n        priceWithTax\n      }\n      residualCertificateService {\n        name\n        priceWithTax\n      }\n      exceptions {\n        code\n        name\n        itemClass {\n          id\n          medicalProcedureMasterId\n          equipmentMasterId\n          sectionCode\n          statementColumn\n          note\n        }\n      }\n      registeredByName\n    }\n  }\n"): typeof import('./graphql').AutoLiabilityStandardsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DocumentFees($on: Date!) {\n    nonInsuredServices(on: $on) {\n      id\n      name\n      category\n      priceWithTax\n    }\n  }\n"): typeof import('./graphql').DocumentFeesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VerifyAutoLiabilityStandard($input: AutoLiabilityStandardInput!) {\n    verifyAutoLiabilityStandard(input: $input) {\n      number\n      description\n      isMatched\n      actual {\n        technical\n        medicine\n        examination\n        other\n        total\n      }\n      expected {\n        total\n      }\n      withStandard {\n        total\n      }\n    }\n  }\n"): typeof import('./graphql').VerifyAutoLiabilityStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterAutoLiabilityStandard($effectiveFrom: Date!, $input: AutoLiabilityStandardInput!) {\n    registerAutoLiabilityStandard(effectiveFrom: $effectiveFrom, input: $input) {\n      standard {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterAutoLiabilityStandardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetStatementColumnExceptions($standardId: Long!, $exceptions: [StatementColumnExceptionInput!]!) {\n    setStatementColumnExceptions(standardId: $standardId, exceptions: $exceptions) {\n      standard {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').SetStatementColumnExceptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CalculationRulePage(\n    $revisionId: Long!\n    $page: Int!\n    $size: Int!\n    $keyword: String\n    $ruleType: CalculationRuleRuleType\n  ) {\n    calculationRulePage(\n      scoreTableRevisionId: $revisionId\n      page: $page\n      size: $size\n      keyword: $keyword\n      ruleType: $ruleType\n    ) {\n      total\n      rows {\n        rule {\n          id\n          ruleType\n          requirement\n          unit\n          maxCount\n          countScope\n          startPoint\n          maxDays\n          ratePercent\n          ageFrom\n          ageTo\n          timeCondition\n          referenceDate\n          needsRecord\n          needsDocument\n          note\n          source\n        }\n        procedure {\n          code\n          name\n        }\n        relatedProcedure {\n          code\n          name\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').CalculationRulePageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RuleFields($ruleType: CalculationRuleRuleType!) {\n    ruleFields(ruleType: $ruleType) {\n      name\n      isRequired\n      meaning\n    }\n  }\n"): typeof import('./graphql').RuleFieldsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterCalculationRule($input: CalculationRuleInput!) {\n    registerCalculationRule(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterCalculationRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateCalculationRule($id: Long!, $input: CalculationRuleInput!) {\n    updateCalculationRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateCalculationRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteCalculationRule($id: Long!) {\n    deleteCalculationRule(ruleId: $id)\n  }\n"): typeof import('./graphql').DeleteCalculationRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CopyCalculationRules($from: Long!, $to: Long!) {\n    copyCalculationRules(fromRevisionId: $from, toRevisionId: $to) {\n      copied\n      copiedOrderCosts\n      abolished {\n        ruleType\n        medicalProcedureMasterId\n        source\n      }\n      abolishedOrderCosts {\n        source\n      }\n    }\n  }\n"): typeof import('./graphql').CopyCalculationRulesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ChargedMedicines($on: Date!) {\n    chargeStandards(on: $on) {\n      otcSimilarMedicines {\n        id\n        medicineMasterId\n        quarterPrice\n        insuredPrice\n        isExemptForPregnancy\n        isExemptForLactation\n        longTermCondition\n        effectiveFrom\n        effectiveTo\n      }\n      otcExemptIndications {\n        id\n        otcSimilarMedicineId\n        indication\n      }\n      longListedMedicines {\n        id\n        medicineMasterId\n        highestGenericPrice\n        halfDifference\n        insuredPrice\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n"): typeof import('./graphql').ChargedMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateOtcSimilarMedicines(\n    $effectiveFrom: Date!\n    $rows: [OtcSimilarMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateOtcSimilarMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateOtcSimilarMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateLongListedMedicines(\n    $effectiveFrom: Date!\n    $rows: [LongListedMedicineInput!]!\n    $abolished: [String!]!\n  ) {\n    updateLongListedMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateLongListedMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterOtcExemptIndications($id: Long!, $indications: [OtcExemptIndicationInput!]!) {\n    registerOtcExemptIndications(otcSimilarMedicineId: $id, indications: $indications) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterOtcExemptIndicationsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ProcedureName($code: String!, $date: Date!) {\n    procedureOn(code: $code, date: $date) {\n      name\n    }\n  }\n"): typeof import('./graphql').ProcedureNameDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MedicineName($code: String!, $date: Date!) {\n    medicineOn(code: $code, date: $date) {\n      name\n    }\n  }\n"): typeof import('./graphql').MedicineNameDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ChargeStandards($on: Date!) {\n    chargeStandards(on: $on) {\n      copaymentLimits {\n        id\n        ageGroup\n        incomeCategory\n        baseAmount\n        baseMedicalCost\n        multipleAmount\n        outpatientAmount\n        outpatientAnnualAmount\n        annualAmount\n        effectiveFrom\n        effectiveTo\n      }\n      mealFees {\n        id\n        kind\n        incomeCategory\n        amount\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n"): typeof import('./graphql').ChargeStandardsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateCopaymentLimits($effectiveFrom: Date!, $rows: [CopaymentLimitInput!]!, $abolished: [String!]!) {\n    updateCopaymentLimits(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateCopaymentLimitsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMealFees($effectiveFrom: Date!, $rows: [MealFeeInput!]!, $abolished: [String!]!) {\n    updateMealFees(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateMealFeesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HospitalSettings {\n    hospitalSettings {\n      medicalInstitution {\n        name\n        institutionCode\n        address\n        phoneNumber\n        accidentInsuranceCode\n        administratorName\n        annualAmbulanceCount\n        isRefillEnabled\n        isTaxExempt\n        taxExemptFrom\n        outpatientDocuments\n        overdueAfterMinutes\n        skipsZeroInvoice\n        hintStartedOn\n      }\n      wards {\n        ward {\n          id\n          name\n          wardType\n          isCommunityCare\n          isDpc\n          validFrom\n          validTo\n        }\n        rooms {\n          id\n          name\n          bedCount\n          areaPerBed\n          roomCharge\n          memo\n          validFrom\n          validTo\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').HospitalSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMedicalInstitution($input: MedicalInstitutionInput!) {\n    updateMedicalInstitution(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateMedicalInstitutionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterWard($input: WardInput!) {\n    registerWard(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterWardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeWard($id: Long!, $effectiveFrom: Date!, $input: WardInput!) {\n    changeWard(wardId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeWardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndWard($id: Long!, $lastDay: Date!) {\n    endWard(wardId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndWardDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterRoom($wardId: Long!, $input: RoomInput!) {\n    registerRoom(wardId: $wardId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterRoomDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeRoom($id: Long!, $effectiveFrom: Date!, $input: RoomInput!) {\n    changeRoom(roomId: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeRoomDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndRoom($id: Long!, $lastDay: Date!) {\n    endRoom(roomId: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndRoomDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllDepartments {\n    departments(includesAll: true) {\n      id\n      name\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllDepartmentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterDepartment($input: DepartmentInput!) {\n    registerDepartment(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterDepartmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeDepartment($id: Long!, $effectiveFrom: Date!, $input: DepartmentInput!) {\n    changeDepartment(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeDepartmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndDepartment($id: Long!, $lastDay: Date!) {\n    endDepartment(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndDepartmentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportDepartments($csv: String!, $isCheckOnly: Boolean!) {\n    importDepartments(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportDepartmentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllVisitPurposes {\n    visitPurposes(includesAll: true) {\n      id\n      name\n      sortOrder\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllVisitPurposesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterVisitPurpose($input: VisitPurposeInput!) {\n    registerVisitPurpose(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterVisitPurposeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeVisitPurpose($id: Long!, $effectiveFrom: Date!, $input: VisitPurposeInput!) {\n    changeVisitPurpose(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeVisitPurposeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndVisitPurpose($id: Long!, $lastDay: Date!) {\n    endVisitPurpose(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndVisitPurposeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportVisitPurposes($csv: String!, $isCheckOnly: Boolean!) {\n    importVisitPurposes(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportVisitPurposesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllPaymentMethods {\n    paymentMethods(includesAll: true) {\n      id\n      name\n      sortOrder\n      isDefaultOutpatient\n      isDefaultInpatient\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllPaymentMethodsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPaymentMethod($input: PaymentMethodInput!) {\n    registerPaymentMethod(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterPaymentMethodDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangePaymentMethod($id: Long!, $effectiveFrom: Date!, $input: PaymentMethodInput!) {\n    changePaymentMethod(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangePaymentMethodDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndPaymentMethod($id: Long!, $lastDay: Date!) {\n    endPaymentMethod(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndPaymentMethodDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportPaymentMethods($csv: String!, $isCheckOnly: Boolean!) {\n    importPaymentMethods(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportPaymentMethodsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllNonInsuredServices {\n    nonInsuredServices(includesAll: true) {\n      id\n      name\n      category\n      selectiveKind\n      needsConsent\n      isPosted\n      priceWithTax\n      taxRate\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllNonInsuredServicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterNonInsuredService($input: NonInsuredServiceInput!) {\n    registerNonInsuredService(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterNonInsuredServiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeNonInsuredService($id: Long!, $effectiveFrom: Date!, $input: NonInsuredServiceInput!) {\n    changeNonInsuredService(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeNonInsuredServiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndNonInsuredService($id: Long!, $lastDay: Date!) {\n    endNonInsuredService(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndNonInsuredServiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportNonInsuredServices($csv: String!, $isCheckOnly: Boolean!) {\n    importNonInsuredServices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportNonInsuredServicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllDosageUsages {\n    dosageUsages(includesAll: true) {\n      id\n      name\n      isAsNeeded\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllDosageUsagesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterDosageUsage($input: DosageUsageInput!) {\n    registerDosageUsage(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterDosageUsageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeDosageUsage($id: Long!, $effectiveFrom: Date!, $input: DosageUsageInput!) {\n    changeDosageUsage(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeDosageUsageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndDosageUsage($id: Long!, $lastDay: Date!) {\n    endDosageUsage(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndDosageUsageDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportDosageUsages($csv: String!, $isCheckOnly: Boolean!) {\n    importDosageUsages(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportDosageUsagesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllLabTests {\n    labTests(includesAll: true) {\n      id\n      name\n      formalName\n      kana\n      jlac10Code\n      testCode\n      parentTestId\n      medicalProcedureMasterId\n      isOrderable\n      isClaimable\n      isExternal\n      laboratoryName\n      resultCategory\n      sortOrder\n      unit\n      decimalPlaces\n      maleLowerLimit\n      maleUpperLimit\n      femaleLowerLimit\n      femaleUpperLimit\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllLabTestsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterLabTest($input: LabTestInput!) {\n    registerLabTest(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterLabTestDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeLabTest($id: Long!, $effectiveFrom: Date!, $input: LabTestInput!) {\n    changeLabTest(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeLabTestDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndLabTest($id: Long!, $lastDay: Date!) {\n    endLabTest(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndLabTestDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllLabTestGroups {\n    labTestGroups {\n      group {\n        id\n        name\n      }\n      labTests {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').AllLabTestGroupsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterLabTestGroup($name: String!, $labTestIds: [Long!]!) {\n    registerLabTestGroup(name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterLabTestGroupDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateLabTestGroup($id: Long!, $name: String!, $labTestIds: [Long!]!) {\n    updateLabTestGroup(id: $id, name: $name, labTestIds: $labTestIds) {\n      group {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateLabTestGroupDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AdoptedMedicines {\n    facilityMedicines(includesAll: true) {\n      isUsable\n      facilityMedicine {\n        id\n        name\n        kana\n        searchKeyword\n        dosageForms\n        unit\n        bloodKind\n        bloodUnitsPerBag\n        bloodVolumeMl\n        bloodSourceVolumeMl\n        validFrom\n        validTo\n      }\n      medicine {\n        code\n        name\n        price\n        unit\n      }\n    }\n  }\n"): typeof import('./graphql').AdoptedMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterFacilityMedicine($input: FacilityMedicineInput!) {\n    registerFacilityMedicine(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterFacilityMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeFacilityMedicine($id: Long!, $effectiveFrom: Date!, $input: FacilityMedicineInput!) {\n    changeFacilityMedicine(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeFacilityMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndFacilityMedicine($id: Long!, $lastDay: Date!) {\n    endFacilityMedicine(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndFacilityMedicineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportFacilityMedicines($csv: String!, $isCheckOnly: Boolean!) {\n    importFacilityMedicines(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportFacilityMedicinesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PreviewNationalMasters($files: NationalMasterFilesInput!) {\n    previewNationalMasters(files: $files) {\n      problems\n      differences {\n        master\n        code\n        change\n        before\n        after\n      }\n    }\n  }\n"): typeof import('./graphql').PreviewNationalMastersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportNationalMasters($files: NationalMasterFilesInput!) {\n    importNationalMasters(files: $files) {\n      id\n    }\n  }\n"): typeof import('./graphql').ImportNationalMastersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportDpcMasters($files: DpcFilesInput!) {\n    importDpcMasters(files: $files) {\n      classifications\n      definitions\n      codingChecks\n    }\n  }\n"): typeof import('./graphql').ImportDpcMastersDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ProcedureNames($ids: [Long!]!) {\n    medicalProcedures(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n"): typeof import('./graphql').ProcedureNamesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query MedicineNames($ids: [Long!]!) {\n    medicines(ids: $ids) {\n      id\n      code\n      name\n    }\n  }\n"): typeof import('./graphql').MedicineNamesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CommentNames($ids: [Long!]!) {\n    comments(ids: $ids) {\n      id\n      code\n      name: text\n    }\n  }\n"): typeof import('./graphql').CommentNamesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VerifyRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    verifyRevision(revisionId: $id, examples: $examples) {\n      examples\n      differences {\n        source\n        item\n        expected\n        actual\n        basis\n      }\n    }\n  }\n"): typeof import('./graphql').VerifyRevisionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ConfirmRevision($id: Long!, $examples: [OfficialExampleInput!]!) {\n    confirmRevision(revisionId: $id, examples: $examples) {\n      revision {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ConfirmRevisionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AccountingsToRecalculate($id: Long!) {\n    accountingsToRecalculate(revisionId: $id) {\n      sessionAccountingId\n      costCalendarId\n      serviceDate\n      yearMonth\n    }\n  }\n"): typeof import('./graphql').AccountingsToRecalculateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HospitalCoefficient($on: Date!) {\n    dpcHospitalCoefficient(on: $on) {\n      total\n      coefficient {\n        basic\n        function1\n        function2\n        emergency\n        transition\n        effectiveFrom\n        effectiveTo\n      }\n    }\n  }\n"): typeof import('./graphql').HospitalCoefficientDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterDpcHospitalCoefficient($effectiveFrom: Date!, $input: CoefficientInput!) {\n    registerDpcHospitalCoefficient(effectiveFrom: $effectiveFrom, input: $input) {\n      total\n    }\n  }\n"): typeof import('./graphql').RegisterDpcHospitalCoefficientDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllOrderCostRules($revisionId: Long!) {\n    orderCostRules(scoreTableRevisionId: $revisionId) {\n      id\n      orderKind\n      requirement\n      role\n      quantityBasis\n      medicalProcedureMasterId\n      commentMasterId\n      source\n    }\n  }\n"): typeof import('./graphql').AllOrderCostRulesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OrderCostConditions($kind: OrderCostRuleOrderKind!) {\n    orderCostConditions(orderKind: $kind) {\n      name\n      values\n    }\n  }\n"): typeof import('./graphql').OrderCostConditionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterOrderCostRule($input: OrderCostRuleInput!) {\n    registerOrderCostRule(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterOrderCostRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateOrderCostRule($id: Long!, $input: OrderCostRuleInput!) {\n    updateOrderCostRule(ruleId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateOrderCostRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteOrderCostRule($id: Long!) {\n    deleteOrderCostRule(ruleId: $id)\n  }\n"): typeof import('./graphql').DeleteOrderCostRuleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllMealItems {\n    mealItems(includesAll: true) {\n      id\n      category\n      name\n      isNone\n      isSpecialDiet\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllMealItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterMealItem($input: MealItemInput!) {\n    registerMealItem(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterMealItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMealItem($id: Long!, $input: MealItemChangeInput!) {\n    updateMealItem(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateMealItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndMealItem($id: Long!, $lastDay: Date!) {\n    endMealItem(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndMealItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportMealItems($csv: String!, $isCheckOnly: Boolean!) {\n    importMealItems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportMealItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllImagingDevices {\n    imagingDevices(includesAll: true) {\n      id\n      name\n      method\n      performance\n      facilityNotation\n      isDigital\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllImagingDevicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterImagingDevice($input: ImagingDeviceInput!) {\n    registerImagingDevice(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterImagingDeviceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeImagingDevice($id: Long!, $effectiveFrom: Date!, $input: ImagingDeviceInput!) {\n    changeImagingDevice(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeImagingDeviceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndImagingDevice($id: Long!, $lastDay: Date!) {\n    endImagingDevice(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndImagingDeviceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportImagingDevices($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingDevices(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportImagingDevicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ImagingPerformances($method: ImagingDeviceMethod!) {\n    imagingPerformances(method: $method)\n  }\n"): typeof import('./graphql').ImagingPerformancesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllImagingOptions {\n    imagingOptions(includesAll: true) {\n      id\n      kind\n      method\n      name\n      diagnosisClass\n      partGroup\n      hasLaterality\n      displayOrder\n      validFrom\n      validTo\n    }\n  }\n"): typeof import('./graphql').AllImagingOptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterImagingOption($input: ImagingOptionInput!) {\n    registerImagingOption(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterImagingOptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeImagingOption($id: Long!, $effectiveFrom: Date!, $input: ImagingOptionInput!) {\n    changeImagingOption(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeImagingOptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndImagingOption($id: Long!, $lastDay: Date!) {\n    endImagingOption(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndImagingOptionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportImagingOptions($csv: String!, $isCheckOnly: Boolean!) {\n    importImagingOptions(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportImagingOptionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllPublicSubsidies {\n    publicSubsidies {\n      subsidy {\n        id\n        lawNumber\n        name\n        issuer\n        regionCode\n        appliesToOutpatient\n        appliesToInpatient\n        mealSubsidy\n        isCeilingManaged\n        isRefundLater\n        showsOnReceipt\n        validFrom\n        validTo\n      }\n      burdenRules {\n        scope\n        incomeCategory\n        calculationType\n        burdenRate\n        burdenNumerator\n        burdenDenominator\n        timeCondition\n        counterRounding\n        claimRounding\n        dailyLimit\n        monthlyLimit\n        monthlyDaysLimit\n        benefitLimit\n      }\n    }\n  }\n"): typeof import('./graphql').AllPublicSubsidiesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPublicSubsidy($input: PublicSubsidyInput!) {\n    registerPublicSubsidy(input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterPublicSubsidyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RevisePublicSubsidy($id: Long!, $input: PublicSubsidyInput!) {\n    revisePublicSubsidy(publicSubsidyId: $id, input: $input) {\n      subsidy {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RevisePublicSubsidyDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DocumentTypeSettings {\n    clinicalDocumentTypes {\n      id\n      name\n      isFixed\n      sortOrder\n    }\n  }\n"): typeof import('./graphql').DocumentTypeSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddClinicalDocumentType($name: String!, $sortOrder: Int!) {\n    addClinicalDocumentType(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n"): typeof import('./graphql').AddClinicalDocumentTypeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateClinicalDocumentType($id: Long!, $name: String!, $sortOrder: Int!) {\n    updateClinicalDocumentType(id: $id, name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateClinicalDocumentTypeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteClinicalDocumentType($id: Long!) {\n    deleteClinicalDocumentType(id: $id)\n  }\n"): typeof import('./graphql').DeleteClinicalDocumentTypeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllMeasurementCategories {\n    measurementCategories {\n      category {\n        id\n        name\n        sortOrder\n      }\n      items {\n        item {\n          id\n          name\n          section\n          description\n          inputType\n          unit\n          decimalPlaces\n          aggregateMethod\n          isRequired\n          isVisibleByDefault\n          abolishedOn\n        }\n        options {\n          label\n          score\n        }\n        normalRanges {\n          ageGroup\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').AllMeasurementCategoriesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterMeasurementCategory($name: String!, $sortOrder: Int!) {\n    registerMeasurementCategory(name: $name, sortOrder: $sortOrder) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterMeasurementCategoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterMeasurementItem($categoryId: Long!, $input: MeasurementItemInput!) {\n    registerMeasurementItem(measurementCategoryId: $categoryId, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterMeasurementItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateMeasurementItem($id: Long!, $input: MeasurementItemChangeInput!) {\n    updateMeasurementItem(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateMeasurementItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AbolishMeasurementItem($id: Long!) {\n    abolishMeasurementItem(id: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').AbolishMeasurementItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeNormalRanges($id: Long!, $effectiveFrom: Date!, $ranges: [NormalRangeInput!]!) {\n    changeNormalRanges(measurementItemId: $id, effectiveFrom: $effectiveFrom, ranges: $ranges) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeNormalRangesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NursingProblemSettings {\n    nursingProblems {\n      id\n      largeItem\n      middleItem\n      smallItem\n      template\n    }\n  }\n"): typeof import('./graphql').NursingProblemSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterNursingProblem($input: NursingProblemInput!) {\n    registerNursingProblem(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterNursingProblemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateNursingProblem($id: Long!, $input: NursingProblemInput!) {\n    updateNursingProblem(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateNursingProblemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveNursingProblem($id: Long!) {\n    removeNursingProblem(id: $id)\n  }\n"): typeof import('./graphql').RemoveNursingProblemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ImportNursingProblems($csv: String!, $isCheckOnly: Boolean!) {\n    importNursingProblems(csv: $csv, isCheckOnly: $isCheckOnly) {\n      registered\n      rejected {\n        line\n        reasons\n      }\n    }\n  }\n"): typeof import('./graphql').ImportNursingProblemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query FolderSettings {\n    patientFileFolders {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').FolderSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPatientFileFolder($name: String!) {\n    registerPatientFileFolder(name: $name) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterPatientFileFolderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RenamePatientFileFolder($id: Long!, $name: String!) {\n    renamePatientFileFolder(id: $id, name: $name) {\n      id\n    }\n  }\n"): typeof import('./graphql').RenamePatientFileFolderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemovePatientFileFolder($id: Long!) {\n    removePatientFileFolder(id: $id)\n  }\n"): typeof import('./graphql').RemovePatientFileFolderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllFacilityCriteria {\n    facilityCriteria {\n      id\n      notation\n      name\n      formula\n      exclusion\n      periodType\n      threshold\n      comparison\n      toleranceMonths\n      formNumber\n      rounding\n      effectiveFrom\n      effectiveTo\n    }\n  }\n"): typeof import('./graphql').AllFacilityCriteriaDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterFacilityCriterion($input: FacilityCriterionInput!) {\n    registerFacilityCriterion(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterFacilityCriterionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndFacilityCriterion($id: Long!, $lastDay: Date!) {\n    endFacilityCriterion(id: $id, effectiveTo: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndFacilityCriterionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllNursingNeedItems {\n    nursingNeedItems {\n      id\n      itemCode\n      points\n      maxDays\n      medicalProcedureMasterId\n      medicineMasterId\n      effectiveFrom\n    }\n  }\n"): typeof import('./graphql').AllNursingNeedItemsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterNursingNeedItem($input: NursingNeedItemInput!) {\n    registerNursingNeedItem(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterNursingNeedItemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ScoreTableRevisions {\n    scoreTableRevisions {\n      id\n      name\n      effectiveFrom\n      status\n      confirmedAt\n    }\n  }\n"): typeof import('./graphql').ScoreTableRevisionsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RegularPrescriptionPlans {\n    regularPrescriptionPlans {\n      schedule {\n        id\n        name\n        cycleDays\n        prescriptionWeekday\n        deadlineDaysBefore\n        deadlineTime\n        appliedFrom\n      }\n      wardIds\n      dates {\n        id\n        prescriptionDate\n        deadlineAt\n        isModified\n      }\n    }\n  }\n"): typeof import('./graphql').RegularPrescriptionPlansDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterRegularPrescriptionSchedule($input: RegularPrescriptionScheduleInput!) {\n    registerRegularPrescriptionSchedule(input: $input) {\n      schedule {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterRegularPrescriptionScheduleDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddRegularPrescriptionDate($scheduleId: Long!, $date: Date!, $deadlineAt: DateTime) {\n    addRegularPrescriptionDate(scheduleId: $scheduleId, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n"): typeof import('./graphql').AddRegularPrescriptionDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeRegularPrescriptionDate($id: Long!, $date: Date!, $deadlineAt: DateTime) {\n    changeRegularPrescriptionDate(id: $id, date: $date, deadlineAt: $deadlineAt) {\n      id\n    }\n  }\n"): typeof import('./graphql').ChangeRegularPrescriptionDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveRegularPrescriptionDate($id: Long!) {\n    removeRegularPrescriptionDate(id: $id)\n  }\n"): typeof import('./graphql').RemoveRegularPrescriptionDateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllOrderSets($on: Date!) {\n    orderSets(on: $on, includesAll: true) {\n      orderSet {\n        id\n        name\n        kind\n        accountingScope\n        orderSetFolderId\n        validFrom\n        validTo\n      }\n      items {\n        itemKind\n        displayName\n        content\n      }\n    }\n    facilityMedicines(on: $on, includesAll: true) {\n      facilityMedicine {\n        id\n      }\n      medicine {\n        code\n      }\n    }\n    orderSetsWithAbolishedCodes(on: $on) {\n      orderSet {\n        id\n      }\n      codes\n    }\n    orderSetFolders {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').AllOrderSetsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OrderSetContent($id: Long!, $on: Date!) {\n    expandOrderSet(orderSetId: $id, startDate: $on) {\n      items {\n        itemKind\n        content\n        displayName\n        unusableCodes\n      }\n    }\n  }\n"): typeof import('./graphql').OrderSetContentDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterOrderSet($input: OrderSetInput!) {\n    registerOrderSet(input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').RegisterOrderSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangeOrderSet($id: Long!, $effectiveFrom: Date!, $input: OrderSetInput!) {\n    changeOrderSet(id: $id, effectiveFrom: $effectiveFrom, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').ChangeOrderSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateOrderSet($id: Long!, $input: OrderSetInput!) {\n    updateOrderSet(id: $id, input: $input) {\n      orderSet {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateOrderSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation EndOrderSet($id: Long!, $lastDay: Date!) {\n    endOrderSet(id: $id, lastDay: $lastDay) {\n      id\n    }\n  }\n"): typeof import('./graphql').EndOrderSetDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterOrderSetFolder($name: String!) {\n    registerOrderSetFolder(name: $name) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterOrderSetFolderDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AllRecordTemplates {\n    recordTemplates {\n      id\n      name\n      clinicalDocumentTypeId\n      content\n    }\n    clinicalDocumentTypes {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').AllRecordTemplatesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterRecordTemplate($input: RecordTemplateInput!) {\n    registerRecordTemplate(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').RegisterRecordTemplateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateRecordTemplate($id: Long!, $input: RecordTemplateInput!) {\n    updateRecordTemplate(id: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateRecordTemplateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveRecordTemplate($id: Long!) {\n    removeRecordTemplate(id: $id)\n  }\n"): typeof import('./graphql').RemoveRecordTemplateDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StaffSettings {\n    staffMembers {\n      permissions\n      staff {\n        id\n        name\n        kana\n        email\n        role\n        occupation\n        departmentId\n        narcoticLicenseNumber\n        joinedOn\n        retiredOn\n      }\n    }\n    doctorOccupations: occupations(role: \"医師\")\n    otherOccupations: occupations(role: \"職員\")\n  }\n"): typeof import('./graphql').StaffSettingsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation InviteStaff($input: StaffInput!) {\n    inviteStaff(input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').InviteStaffDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateStaff($id: Long!, $input: StaffChangeInput!) {\n    updateStaff(staffId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateStaffDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteStaffAccount($id: Long!) {\n    deleteStaffAccount(staffId: $id) {\n      id\n    }\n  }\n"): typeof import('./graphql').DeleteStaffAccountDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation GrantPermission($id: Long!, $permission: StaffPermissionPermission!) {\n    grantPermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n"): typeof import('./graphql').GrantPermissionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RevokePermission($id: Long!, $permission: StaffPermissionPermission!) {\n    revokePermission(staffId: $id, permission: $permission) {\n      permissions\n    }\n  }\n"): typeof import('./graphql').RevokePermissionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetSimulatedQualificationSystem($isAvailable: Boolean!) {\n    setSimulatedQualificationSystem(isAvailable: $isAvailable)\n  }\n"): typeof import('./graphql').SetSimulatedQualificationSystemDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetSimulatedPaymentMachine($isAvailable: Boolean!) {\n    setSimulatedPaymentMachine(isAvailable: $isAvailable)\n  }\n"): typeof import('./graphql').SetSimulatedPaymentMachineDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SimulatorStatus {\n    simulatorStatus {\n      claimRejection\n      isPaymentMachineAvailable\n      isPrescriptionServiceAvailable\n      isQualificationSystemAvailable\n    }\n  }\n"): typeof import('./graphql').SimulatorStatusDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetSimulatedPrescriptionService($isAvailable: Boolean!) {\n    setSimulatedPrescriptionService(isAvailable: $isAvailable)\n  }\n"): typeof import('./graphql').SetSimulatedPrescriptionServiceDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetSimulatedClaimRejection($reason: String) {\n    setSimulatedClaimRejection(reason: $reason) {\n      claimRejection\n    }\n  }\n"): typeof import('./graphql').SetSimulatedClaimRejectionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query AcceptedClaimFiles($claimMonth: String!) {\n    claimFiles(claimMonth: $claimMonth) {\n      file {\n        id\n        payer\n        fileName\n        status\n        receiptCount\n      }\n    }\n  }\n"): typeof import('./graphql').AcceptedClaimFilesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReturnSimulatedReceipts($claimFileId: Long!, $claims: [SimulatedReturnInput!]!) {\n    returnSimulatedReceipts(claimFileId: $claimFileId, claims: $claims) {\n      fileName\n    }\n  }\n"): typeof import('./graphql').ReturnSimulatedReceiptsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation IssueSimulatedNotice(\n    $claimFileId: Long!\n    $kind: ReviewNoticeKind!\n    $changes: [SimulatedReviewInput!]!\n    $paidAmount: Decimal\n  ) {\n    issueSimulatedNotice(claimFileId: $claimFileId, kind: $kind, changes: $changes, paidAmount: $paidAmount) {\n      fileName\n    }\n  }\n"): typeof import('./graphql').IssueSimulatedNoticeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PlanHospitalization($patientId: Long!, $input: HospitalizationInput!) {\n    planHospitalization(patientId: $patientId, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').PlanHospitalizationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateHospitalization($id: Long!, $input: HospitalizationInput!) {\n    updateHospitalization(id: $id, input: $input) {\n      hospitalization {\n        id\n      }\n    }\n  }\n"): typeof import('./graphql').UpdateHospitalizationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OtherStays($patientId: Long!) {\n    hospitalizations(patientId: $patientId) {\n      hospitalization {\n        id\n        status\n      }\n    }\n  }\n"): typeof import('./graphql').OtherStaysDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BedChoices($on: Date!) {\n    availableWards(on: $on) {\n      ward {\n        id\n        name\n      }\n      rooms {\n        id\n        name\n        bedCount\n        roomCharge\n      }\n    }\n    wardStatus(date: $on) {\n      wards {\n        rooms {\n          room {\n            id\n            bedCount\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').BedChoicesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AssessNursingNeed($id: Long!, $date: Date!, $input: NursingNeedBInput!) {\n    assessNursingNeed(hospitalizationId: $id, date: $date, input: $input) {\n      state\n    }\n  }\n"): typeof import('./graphql').AssessNursingNeedDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ExcludeFromNursingNeed($id: Long!, $date: Date!, $reason: NursingNeedAssessmentExcludedReason!) {\n    excludeFromNursingNeed(hospitalizationId: $id, date: $date, reason: $reason) {\n      state\n    }\n  }\n"): typeof import('./graphql').ExcludeFromNursingNeedDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NursingNeeds($wardId: Long!, $date: Date!, $monthStart: Date!) {\n    nursingNeeds(wardId: $wardId, date: $date) {\n      hospitalizationId\n      dayNumber\n      isAssessmentDay\n      isAlwaysExcluded\n      state\n      excludedReason\n      aPoints\n      bPoints\n      cPoints\n      items\n      bDetail\n      bAssessedOn\n      meetsStandard\n      patient {\n        patientNumber\n        name\n      }\n    }\n    nursingNeedSummary(wardId: $wardId, from: $monthStart, to: $date) {\n      nursingNeedType\n      matchingDays\n      assessedDays\n      ratio\n      ambulanceCoefficient\n      index\n      unassessedDays\n    }\n  }\n"): typeof import('./graphql').NursingNeedsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PrintPatientLabel($kind: BarcodeLabelKind!, $patientId: Long!) {\n    printLabels(kind: $kind, patientId: $patientId) {\n      kind\n      label {\n        code\n      }\n      patient {\n        patientNumber\n        name\n        kana\n        birthDate\n        sex\n      }\n      stay {\n        ward {\n          name\n        }\n        room {\n          name\n          bedCount\n        }\n        location {\n          bedPosition\n        }\n        department {\n          name\n        }\n        doctor {\n          name\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').PrintPatientLabelDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveWardPlan($wardId: Long!, $version: Int!, $input: WardPlanInput!) {\n    saveWardPlan(wardId: $wardId, version: $version, input: $input) {\n      version\n    }\n  }\n"): typeof import('./graphql').SaveWardPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteWardPlan($wardId: Long!, $version: Int!) {\n    deleteWardPlan(wardId: $wardId, version: $version)\n  }\n"): typeof import('./graphql').DeleteWardPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardPlan($wardId: Long!, $on: Date!) {\n    wardPlan(wardId: $wardId, on: $on) {\n      columns\n      rows\n      version\n      items {\n        kind\n        roomId\n        label\n        x\n        y\n        width\n        height\n      }\n    }\n  }\n"): typeof import('./graphql').WardPlanDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query RoomConsents($patientId: Long!) {\n    uninsuredConsents(patientId: $patientId) {\n      state\n      consent {\n        roomId\n      }\n    }\n  }\n"): typeof import('./graphql').RoomConsentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateRoomMemo($roomId: Long!, $memo: String) {\n    updateRoomMemo(roomId: $roomId, memo: $memo) {\n      id\n    }\n  }\n"): typeof import('./graphql').UpdateRoomMemoDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PlanTransfer($id: Long!, $input: TransferInput!) {\n    planTransfer(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').PlanTransferDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PlanDepartmentChange($id: Long!, $input: DepartmentChangeInput!) {\n    planDepartmentChange(hospitalizationId: $id, input: $input) {\n      id\n    }\n  }\n"): typeof import('./graphql').PlanDepartmentChangeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation PlanDischarge($id: Long!, $plannedOn: Date!, $plannedAt: DateTime) {\n    planDischarge(hospitalizationId: $id, plannedOn: $plannedOn, plannedAt: $plannedAt) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').PlanDischargeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CompleteAdmission($id: Long!, $admittedAt: DateTime) {\n    completeAdmission(id: $id, admittedAt: $admittedAt) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').CompleteAdmissionDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CompleteDischarge($id: Long!, $dischargedAt: DateTime, $destination: String!) {\n    completeDischarge(hospitalizationId: $id, dischargedAt: $dischargedAt, dischargeDestination: $destination) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').CompleteDischargeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    registerOutsideVisit(hospitalizationId: $id, input: $input) {\n      explanation\n    }\n  }\n"): typeof import('./graphql').RegisterOutsideVisitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateOutsideVisit($id: Long!, $input: OutsideVisitInput!) {\n    updateOutsideVisit(id: $id, input: $input) {\n      explanation\n    }\n  }\n"): typeof import('./graphql').UpdateOutsideVisitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveOutsideVisit($id: Long!) {\n    removeOutsideVisit(id: $id)\n  }\n"): typeof import('./graphql').RemoveOutsideVisitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PrepareOutsideVisit($id: Long!, $visitedOn: Date!, $claim: OutsideClaimInput!) {\n    prepareOutsideVisit(hospitalizationId: $id, visitedOn: $visitedOn, claim: $claim) {\n      deductionPercent\n      settlement\n      ward {\n        isDpc\n      }\n      referralLetters {\n        id\n        title\n        storageKey\n      }\n    }\n  }\n"): typeof import('./graphql').PrepareOutsideVisitDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelHospitalization($id: Long!) {\n    cancelHospitalization(id: $id)\n  }\n"): typeof import('./graphql').CancelHospitalizationDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelDischarge($id: Long!) {\n    cancelDischarge(hospitalizationId: $id) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').CancelDischargeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CompleteTransfer($id: Long!, $actual: TransferInput) {\n    completeTransfer(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').CompleteTransferDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelTransfer($id: Long!) {\n    cancelTransfer(id: $id)\n  }\n"): typeof import('./graphql').CancelTransferDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CompleteDepartmentChange($id: Long!, $actual: DepartmentChangeInput) {\n    completeDepartmentChange(id: $id, actual: $actual) {\n      dayNumber\n    }\n  }\n"): typeof import('./graphql').CompleteDepartmentChangeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelDepartmentChange($id: Long!) {\n    cancelDepartmentChange(id: $id)\n  }\n"): typeof import('./graphql').CancelDepartmentChangeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Stay($id: Long!) {\n    hospitalization(id: $id) {\n      dayNumber\n      isStartDateUnverified\n      hospitalization {\n        id\n        status\n        admittedOn\n        dischargedOn\n        dischargedAt\n        feeStartDate\n        dischargeDestination\n        admissionSource\n        admissionSourceName\n        isEmergency\n        isCommunityCareTarget\n        isOver90DaysExempt\n        over90DaysReason\n      }\n      patient {\n        id\n        patientNumber\n        name\n        birthDate\n        sex\n      }\n      location {\n        bedPosition\n      }\n      ward {\n        id\n        name\n      }\n      room {\n        id\n        name\n        bedCount\n      }\n      department {\n        id\n        name\n      }\n      doctor {\n        id\n        name\n      }\n    }\n    movementHistory(hospitalizationId: $id) {\n      locations {\n        id\n        isCompleted\n        movedAt\n        wardId\n        roomId\n        bedPosition\n      }\n      departments {\n        id\n        isCompleted\n        startDate\n        departmentId\n        doctorId\n      }\n    }\n    outsideVisits(hospitalizationId: $id) {\n      explanation\n      outsideVisit {\n        id\n        visitedOn\n        institutionName\n        institutionCode\n        departmentName\n        reason\n        deductionPercent\n        settlement\n        claim {\n          includesBundledServices\n          includesExpensiveScan\n          isSettledByAgreement\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').StayDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardTasks($wardId: Long!, $date: Date!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      isOverdue\n      performerName\n      roomName\n      patient {\n        id\n        patientNumber\n        name\n      }\n      alerts {\n        ...PatientAlerts\n      }\n      task {\n        ...TaskFields\n      }\n      rp {\n        ...RpFields\n      }\n      record {\n        ...AdministrationFields\n      }\n    }\n  }\n"): typeof import('./graphql').WardTasksDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PatientByWristband($code: String!) {\n    patientByWristband(code: $code) {\n      patient {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').PatientByWristbandDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query DischargedPatients($wardId: Long) {\n    patientList(category: \"退院済み\", wardId: $wardId, limit: 100) {\n      hospitalization {\n        hospitalization {\n          id\n          dischargedOn\n        }\n        ward {\n          name\n        }\n        room {\n          name\n        }\n      }\n      patient {\n        patient {\n          id\n          patientNumber\n          name\n          kana\n          sex\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').DischargedPatientsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardOverview($date: Date!) {\n    wardOverview(date: $date) {\n      bedCount\n      occupiedBeds\n      occupancyRate\n      wards {\n        bedCount\n        occupiedBeds\n        ward {\n          id\n          name\n          wardType\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WardOverviewDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment WardMovementFields on WardMovement {\n    kind\n    hospitalizationId\n    plannedOn\n    patient {\n      id\n      patientNumber\n      name\n      kana\n      sex\n    }\n    fromWard {\n      name\n    }\n    fromRoom {\n      name\n    }\n    toWard {\n      name\n    }\n    toRoom {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').WardMovementFieldsFragmentDoc;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardStatus($date: Date!, $wardId: Long) {\n    wardStatus(date: $date, wardId: $wardId) {\n      unassigned {\n        ...WardMovementFields\n      }\n      arrivals {\n        ...WardMovementFields\n      }\n      departures {\n        ...WardMovementFields\n      }\n      wards {\n        occupancy {\n          ward {\n            id\n            name\n          }\n        }\n        rooms {\n          occupiedBeds\n          sex\n          room {\n            id\n            name\n            wardId\n            bedCount\n            roomCharge\n            memo\n          }\n          patients {\n            hospitalizationId\n            bedPosition\n            dayNumber\n            plannedDischargeOn\n            daysUntilDischarge\n            patient {\n              id\n              patientNumber\n              name\n              kana\n              birthDate\n              sex\n            }\n            alerts {\n              ...PatientAlerts\n            }\n            department {\n              name\n            }\n            doctor {\n              id\n              name\n            }\n          }\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WardStatusDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardWork($wardId: Long!, $date: Date!, $needsAssessment: Boolean!) {\n    scheduledTasks(wardId: $wardId, from: $date) {\n      status\n      rp {\n        usageName\n      }\n    }\n    nursingNeeds(wardId: $wardId, date: $date) @include(if: $needsAssessment) {\n      state\n    }\n  }\n"): typeof import('./graphql').WardWorkDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VitalsCategory {\n    measurementCategories {\n      category {\n        id\n        name\n        isStandard\n      }\n    }\n  }\n"): typeof import('./graphql').VitalsCategoryDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {\n    wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {\n      patient {\n        id\n        patientNumber\n        name\n      }\n      items {\n        isVisible\n        item {\n          id\n          name\n          unit\n          inputType\n          decimalPlaces\n        }\n        normalRange {\n          lowerLimit\n          upperLimit\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WardMeasurementSheetsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {\n    saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {\n      recordedBy\n    }\n  }\n"): typeof import('./graphql').SaveWardMeasurementsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Doctors {\n    staffMembers {\n      staff {\n        id\n        name\n        role\n        joinedOn\n        retiredOn\n      }\n    }\n  }\n"): typeof import('./graphql').DoctorsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Wards {\n    hospitalSettings {\n      wards {\n        ward {\n          id\n          name\n          validTo\n          isDpc\n        }\n        rooms {\n          id\n          name\n          bedCount\n          validTo\n        }\n      }\n    }\n  }\n"): typeof import('./graphql').WardsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VisitPurposes($on: Date) {\n    visitPurposes(on: $on) {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').VisitPurposesDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Departments($on: Date) {\n    departments(on: $on) {\n      id\n      name\n    }\n  }\n"): typeof import('./graphql').DepartmentsDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Me {\n    home {\n      permissions\n      medicalInstitution {\n        name\n        hintStartedOn\n      }\n      staff {\n        id\n        name\n        role\n        occupation\n        hpkiVerifiedAt\n      }\n    }\n  }\n"): typeof import('./graphql').MeDocument;
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StaffNames {\n    staffMembers {\n      staff {\n        id\n        name\n      }\n    }\n  }\n"): typeof import('./graphql').StaffNamesDocument;


export function graphql(source: string) {
  return (documents as any)[source] ?? {};
}
