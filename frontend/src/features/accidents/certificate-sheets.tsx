import { PrintRows } from "@/components/print-dialog";
import { formatShortDate } from "@/lib/format";
import type { AccidentCertificate, DisabilityCertificate } from "./types";

type Person = { name: string; birthDate?: string; sex?: string; address?: string };
export type CertificateSheetData = Omit<AccidentCertificate, "id" | "accidentId" | "version" | "status">;
export type DisabilitySheetData = Omit<
  DisabilityCertificate,
  "id" | "accidentId" | "version" | "status" | "handedOn" | "handedTo"
>;
type Institution = { name: string; address: string; phone: string };

function Heading({ title, patient }: { title: string; patient: Person }) {
  return (
    <>
      <p className="text-center text-2xl font-bold tracking-widest">{title}</p>
      <p>
        <span className="text-lg font-bold">{patient.name}</span>
        {patient.birthDate && `　${formatShortDate(patient.birthDate)}生`}
        {patient.sex && `　${patient.sex}`}
        {patient.address && <span className="block text-sm">{patient.address}</span>}
      </p>
    </>
  );
}

function Signature({ doctor, on, institution }: { doctor: string; on?: string; institution: Institution }) {
  return (
    <div className="mt-auto text-right text-sm">
      <p>上記のとおり診断します。　{on ? formatShortDate(on) : "（まだ確定していません）"}</p>
      <p>{institution.name}</p>
      <p>{institution.address}</p>
      <p>医師　{doctor}</p>
    </div>
  );
}

const Paragraph = ({ title, children }: { title: string; children: React.ReactNode }) => (
  <section className="text-sm">
    <h3 className="font-bold">{title}</h3>
    <p className="whitespace-pre-wrap">{children || "―"}</p>
  </section>
);

/** 自賠責の診断書（UC-083） */
export function CertificateSheet({
  certificate: c,
  patient,
  institution,
}: {
  certificate: CertificateSheetData;
  patient: Person;
  institution: Institution;
}) {
  return (
    <>
      <Heading title="診断書" patient={patient} />
      <PrintRows
        rows={[
          ["傷病名", c.diseases.map((d) => `${d.name}（${formatShortDate(d.startedOn)}～）`).join("、")],
          ["対象の期間", `${formatShortDate(c.periodStart)}～${formatShortDate(c.periodEnd)}`],
          ["入院の日数", `${c.inpatientDays}日`],
          ["通院の実日数", `${c.outpatientDays}日`],
          ["初診時の意識障害", c.initialConsciousness],
          ["前からの病気と障害", c.preExisting],
          ["固定具と期間", c.fixation || "なし"],
          ["付き添いが必要だった理由", c.attendantReason || "必要なし"],
          ["後遺障害の見込み", c.residualDisability],
          ["転帰", c.healedOn ? `${c.outcome}　${formatShortDate(c.healedOn)}` : c.outcome],
        ]}
      />
      <Paragraph title="症状の経過、治療の内容、今後の見通し">{c.course}</Paragraph>
      <Paragraph title="主な検査の所見">{c.findings}</Paragraph>
      <Signature doctor={c.doctor} on={c.confirmedAt} institution={institution} />
    </>
  );
}

/** 後遺障害診断書（UC-089）。等級は書かない（BR-361） */
export function DisabilitySheet({
  certificate: c,
  accidentDate,
  patient,
  institution,
}: {
  certificate: DisabilitySheetData;
  accidentDate: string;
  patient: Person;
  institution: Institution;
}) {
  const cell = "border border-neutral-400 px-2 py-1";
  const motions = c.findings.filter((f) => f.kind === "関節の可動域");
  const others = c.findings.filter((f) => f.kind !== "関節の可動域");
  return (
    <>
      <Heading title="後遺障害診断書" patient={patient} />
      <PrintRows
        rows={[
          ["受傷日", formatShortDate(accidentDate)],
          ["症状固定日", formatShortDate(c.symptomFixedOn)],
          ["職業", c.occupation || "―"],
          ["傷病名", c.diseaseNames],
          ["自院の入院", `${c.inpatientDays}日`],
          ["自院の通院の実日数", `${c.outpatientDays}日`],
          ["前からあった障害", c.preExisting],
        ]}
      />
      <Paragraph title="自覚症状">{c.subjectiveSymptoms}</Paragraph>
      <Paragraph title="他覚的な所見と検査の結果">{c.objectiveFindings}</Paragraph>
      {motions.length > 0 && (
        <table className="w-full border-collapse text-sm">
          <thead>
            <tr>
              {["関節", "運動", "他動 右", "他動 左", "自動 右", "自動 左"].map((head) => (
                <th key={head} scope="col" className={`${cell} font-normal`}>
                  {head}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {motions.map((f, index) => (
              <tr key={index}>
                <td className={cell}>{f.site}</td>
                <td className={cell}>{f.movement}</td>
                {[f.passiveRight, f.passiveLeft, f.activeRight, f.activeLeft].map((value, i) => (
                  <td key={i} className={`${cell} text-right`}>
                    {value && `${value}度`}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {others.map((f, index) => (
        <Paragraph key={index} title={`${f.kind}　${f.site}`}>
          {f.description}
        </Paragraph>
      ))}
      <Paragraph title="今後の見通し">{c.prospect}</Paragraph>
      <Signature doctor={c.doctor} on={c.confirmedAt} institution={institution} />
    </>
  );
}
