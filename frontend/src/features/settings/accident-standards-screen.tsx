"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable, type Column } from "@/components/data-table";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { STANDARD_METHODS } from "@/features/accidents/types";
import { graphql } from "@/gql";
import type {
  AutoLiabilityStandardInput,
  AutoLiabilityStandardsQuery,
  StatementColumnExceptionInput,
  VerifyAutoLiabilityStandardQuery,
} from "@/gql/graphql";
import { addMonths, formatPeriod, isActiveOn } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { AccidentFeeItemSection } from "./accident-fee-items";
import { procedureField } from "./code-field";
import { MasterSection } from "./master-section";
import { decimalText, textOrNull } from "./master-values";
import { useCan } from "./permissions";
import { SettingsLayout } from "./settings-layout";

const STANDARDS = graphql(`
  query AutoLiabilityStandards {
    autoLiabilityStandards {
      standard {
        id
        method
        technicalUnitPrice
        medicineUnitPrice
        technicalRatePercent
        certificateServiceId
        statementServiceId
        residualCertificateServiceId
        validFrom
        validTo
      }
      certificateService {
        name
        priceWithTax
      }
      statementService {
        name
        priceWithTax
      }
      residualCertificateService {
        name
        priceWithTax
      }
      exceptions {
        code
        name
        itemClass {
          id
          medicalProcedureMasterId
          equipmentMasterId
          sectionCode
          statementColumn
          note
        }
      }
      registeredByName
    }
  }
`);

const DOCUMENT_FEES = graphql(`
  query DocumentFees($on: Date!) {
    nonInsuredServices(on: $on) {
      id
      name
      category
      priceWithTax
    }
  }
`);

const VERIFY = graphql(`
  query VerifyAutoLiabilityStandard($input: AutoLiabilityStandardInput!) {
    verifyAutoLiabilityStandard(input: $input) {
      number
      description
      isMatched
      actual {
        technical
        medicine
        examination
        other
        total
      }
      expected {
        total
      }
      withStandard {
        total
      }
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterAutoLiabilityStandard($effectiveFrom: Date!, $input: AutoLiabilityStandardInput!) {
    registerAutoLiabilityStandard(effectiveFrom: $effectiveFrom, input: $input) {
      standard {
        id
      }
    }
  }
`);

const SET_EXCEPTIONS = graphql(`
  mutation SetStatementColumnExceptions($standardId: Long!, $exceptions: [StatementColumnExceptionInput!]!) {
    setStatementColumnExceptions(standardId: $standardId, exceptions: $exceptions) {
      standard {
        id
      }
    }
  }
`);

type Standard = AutoLiabilityStandardsQuery["autoLiabilityStandards"][number];
type Exception = Standard["exceptions"][number];
type Example = VerifyAutoLiabilityStandardQuery["verifyAutoLiabilityStandard"][number];

const VIEWS = ["自院の計算基準", "労災と自賠責だけの項目", "明細書の欄の例外"] as const;
const isPublic = (method: string | undefined) => method === "自賠責の基準";

/** S43 労災と自賠責の基準（UC-078、UC-079） */
export function AccidentStandardsScreen() {
  const [view, setView] = useState<string>(VIEWS[0]);
  const today = useNow()?.slice(0, 10);
  return (
    <SettingsLayout current="労災と自賠責の基準">
      <div className="mb-5">
        <Chips label="設定の種類" options={VIEWS} value={view} onChange={setView} />
      </div>
      {view === VIEWS[1] ? (
        <AccidentFeeItemSection />
      ) : (
        today && (view === VIEWS[2] ? <ExceptionSection today={today} /> : <StandardSection today={today} />)
      )}
    </SettingsLayout>
  );
}

const inputOf = ({ standard }: Standard): AutoLiabilityStandardInput => ({
  method: standard.method,
  certificateServiceId: standard.certificateServiceId,
  statementServiceId: standard.statementServiceId,
  residualCertificateServiceId: standard.residualCertificateServiceId,
  ...(isPublic(standard.method)
    ? { technicalRatePercent: standard.technicalRatePercent }
    : { technicalUnitPrice: standard.technicalUnitPrice, medicineUnitPrice: standard.medicineUnitPrice }),
});

function StandardSection({ today }: { today: string }) {
  const query = useData(STANDARDS, {});
  const canEdit = useCan("マスター編集");
  const [isEditing, setIsEditing] = useState(false);
  const standards = query.data?.autoLiabilityStandards ?? [];
  const current = standards.find(({ standard }) => isActiveOn(today, standard.validFrom, standard.validTo));
  const latest = standards[0];

  return (
    <div className="flex flex-col gap-7">
      <section aria-label="自院の計算基準">
        <ScreenTitle title="自院の計算基準" note="患者ごと、外来と入院ごとに使い分けることはできません">
          <Button disabled={!canEdit || !query.data} onClick={() => setIsEditing(true)}>
            {latest ? "基準を変える" : "基準を登録"}
          </Button>
        </ScreenTitle>
        <Loaded query={query}>
          {() => (
            <DataTable
              rows={standards.map((row) => ({ ...row, id: String(row.standard.id) }))}
              title={({ standard }) => standard.method}
              titleHeader="計算の方法"
              detail={({ registeredByName }) => registeredByName}
              empty="計算基準がないので、自賠責の会計を計算できません。"
              columns={[
                {
                  header: "1 点の単価",
                  width: "w-48",
                  cell: ({ standard: { technicalUnitPrice, medicineUnitPrice } }) =>
                    Number(technicalUnitPrice) === Number(medicineUnitPrice)
                      ? `${Number(technicalUnitPrice)}円`
                      : `技術 ${Number(technicalUnitPrice)}円　薬剤等 ${Number(medicineUnitPrice)}円`,
                },
                {
                  header: "加算率",
                  width: "w-18",
                  align: "right",
                  cell: ({ standard }) => `${standard.technicalRatePercent}%`,
                },
                {
                  header: "文書料",
                  width: "w-56",
                  wrap: true,
                  cell: (row) =>
                    (
                      [
                        ["診断書", row.certificateService],
                        ["明細書", row.statementService],
                        ["後遺障害", row.residualCertificateService],
                      ] as const
                    )
                      .map(([label, fee]) => fee && `${label} ${formatYen(Number(fee.priceWithTax))}`)
                      .filter(Boolean)
                      .join("　"),
                },
                {
                  header: "期間",
                  width: "w-46",
                  cell: ({ standard }) => (
                    <span className="flex items-center gap-1.5">
                      {formatPeriod(standard.validFrom, standard.validTo)}
                      {standard.id === current?.standard.id && <Badge variant="done">今日</Badge>}
                    </span>
                  ),
                },
              ]}
            />
          )}
        </Loaded>
      </section>
      {(current ?? latest) && <Examples standard={(current ?? latest)!} />}
      {isEditing && <StandardDialog latest={latest} today={today} onClose={() => setIsEditing(false)} />}
    </div>
  );
}

/** 公開された計算例との照合（UC-079 の手順 6） */
function Examples({ standard }: { standard: Standard }) {
  const query = useData(VERIFY, { input: inputOf(standard) });
  const amount = (header: string, key: keyof Example["actual"]): Column<Example & { id: string }> => ({
    header,
    width: "w-26",
    align: "right",
    cell: ({ actual }) =>
      key === "total" ? <strong>{formatYen(Number(actual.total))}</strong> : formatYen(Number(actual[key])),
  });
  return (
    <Section title="計算例との照合" note="計算の式と端数の処理が合っているかを、例ごとの単価と加算率で確かめます">
      <Loaded query={query}>
        {({ verifyAutoLiabilityStandard }) => (
          <DataTable
            rows={verifyAutoLiabilityStandard.map((row) => ({ ...row, id: String(row.number) }))}
            title={({ number }) => `例 ${number}`}
            titleHeader="例"
            detail={({ description }) => description}
            columns={[
              amount("A 技術", "technical"),
              amount("B 薬剤等", "medicine"),
              amount("C 診察", "examination"),
              amount("D その他", "other"),
              amount("合計", "total"),
              {
                header: "照合",
                width: "w-20",
                cell: ({ isMatched, expected }) =>
                  isMatched ? (
                    <Badge variant="done">一致</Badge>
                  ) : (
                    <Badge variant="problem">答えは {formatYen(Number(expected.total))}</Badge>
                  ),
              },
              {
                header: "自院の基準では",
                width: "w-28",
                align: "right",
                cell: ({ withStandard }) => formatYen(Number(withStandard.total)),
              },
            ]}
          />
        )}
      </Loaded>
    </Section>
  );
}

function StandardDialog({
  latest,
  today,
  onClose,
}: {
  latest: Standard | undefined;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { data } = useData(DOCUMENT_FEES, { on: today });
  if (!data) return null;
  // 文書料を先に並べる
  const documents = data.nonInsuredServices
    .toSorted((a, b) => Number(b.category?.includes("文書") ?? false) - Number(a.category?.includes("文書") ?? false))
    .map(({ id, name, priceWithTax }) => ({
      value: String(id),
      label: `${name}　${formatYen(Number(priceWithTax))}`,
    }));
  const from = latest?.standard;
  const fee = (name: string, label: string, required = false) =>
    ({ name, label, type: "select", options: documents, required, width: "half" }) as const;
  const price = (name: string, label: string) =>
    ({
      name,
      label,
      type: "number",
      unit: "円",
      required: true,
      width: "half",
      when: (v: FormValues) => v.method === "自院の単価",
    }) as const;
  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title={latest ? "計算基準を変える" : "計算基準を登録"}
      description="適用開始日から、すべての自賠責の会計に使います。送付済みの明細書は変わりません。"
      fields={[
        {
          name: "method",
          label: "計算の方法",
          type: "select",
          options: STANDARD_METHODS,
          required: true,
          width: "half",
        },
        { name: "effectiveFrom", label: "適用開始日", type: "date", required: true, width: "half" },
        {
          name: "technicalRatePercent",
          label: "技術と診察の加算率",
          type: "number",
          unit: "%",
          required: true,
          width: "half",
          when: (v) => isPublic(v.method),
        },
        price("technicalUnitPrice", "技術の 1 点の単価"),
        price("medicineUnitPrice", "薬剤等の 1 点の単価"),
        fee("certificateServiceId", "診断書料", true),
        fee("statementServiceId", "明細書料"),
        fee("residualCertificateServiceId", "後遺障害診断書料"),
      ]}
      initial={{
        method: from?.method ?? STANDARD_METHODS[0],
        effectiveFrom: latest ? `${addMonths(`${today.slice(0, 7)}-01`, 1).slice(0, 7)}-01` : today,
        technicalRatePercent: String(from?.technicalRatePercent || ""),
        technicalUnitPrice: decimalText(from?.technicalUnitPrice ?? null),
        medicineUnitPrice: decimalText(from?.medicineUnitPrice ?? null),
        certificateServiceId: String(from?.certificateServiceId ?? ""),
        statementServiceId: String(from?.statementServiceId ?? ""),
        residualCertificateServiceId: String(from?.residualCertificateServiceId ?? ""),
      }}
      note={(v) =>
        isPublic(v.method) ? (
          <Notice tone="info">
            1 点の単価は、施設の設定（課税か非課税か）で決まります。文書料には加算率を掛けません。
          </Notice>
        ) : (
          v.method && <Notice tone="pending">自由診療として請求します。加算率は使いません。</Notice>
        )
      }
      onSave={async ({ effectiveFrom, ...v }) => {
        const idOrNull = (value: string) => (value ? Number(value) : null);
        await act(REGISTER, {
          effectiveFrom,
          input: {
            method: v.method as Standard["standard"]["method"],
            certificateServiceId: Number(v.certificateServiceId),
            statementServiceId: idOrNull(v.statementServiceId),
            residualCertificateServiceId: idOrNull(v.residualCertificateServiceId),
            ...(isPublic(v.method)
              ? { technicalRatePercent: Number(v.technicalRatePercent) }
              : { technicalUnitPrice: v.technicalUnitPrice, medicineUnitPrice: v.medicineUnitPrice }),
          },
        });
        onClose();
      }}
    />
  );
}

const TARGETS = ["診療行為", "区分番号", "特定器材"] as const;
const targetOf = ({ itemClass }: Exception) =>
  itemClass.sectionCode ? "区分番号" : itemClass.equipmentMasterId ? "特定器材" : "診療行為";
const exceptionInput = (row: Exception): StatementColumnExceptionInput => ({
  [CODE_KEYS[targetOf(row)]]: row.code,
  statementColumn: row.itemClass.statementColumn,
  note: row.itemClass.note,
});
const CODE_KEYS = { 診療行為: "procedureCode", 区分番号: "sectionCode", 特定器材: "equipmentCode" } as const;

/** 明細書の欄の例外（UC-079 の手順 5）。まとめて入れ替えるので、ほかの行も一緒に渡す */
function ExceptionSection({ today }: { today: string }) {
  const act = useAction();
  const query = useData(STANDARDS, {});
  const current = query.data?.autoLiabilityStandards.find(({ standard }) =>
    isActiveOn(today, standard.validFrom, standard.validTo),
  );
  const rows = (current?.exceptions ?? []).map((row) => ({ ...row, id: row.itemClass.id }));
  const save = (next: StatementColumnExceptionInput[]) =>
    act(SET_EXCEPTIONS, { standardId: current!.standard.id, exceptions: next });
  const others = (id?: number) => rows.filter((row) => row.id !== id).map(exceptionInput);
  const toInput = (v: FormValues): StatementColumnExceptionInput => ({
    [CODE_KEYS[v.target as keyof typeof CODE_KEYS]]: v[CODE_KEYS[v.target as keyof typeof CODE_KEYS]],
    statementColumn: v.statementColumn as StatementColumnExceptionInput["statementColumn"],
    note: textOrNull(v.note),
  });
  return (
    <MasterSection
      title="明細書の欄の例外"
      note="初期値は、薬が「薬剤等」、ほかの点数が「技術」。違う項目だけを登録します"
      query={query}
      rows={rows}
      readOnly={query.data && !current ? "先に、自院の計算基準を登録してください。" : undefined}
      nameHeader="項目"
      nameOf={(row) => row.name}
      detailOf={(row) => `${targetOf(row)}　${row.code}`}
      searchOf={(row) => [row.code]}
      columns={[
        { header: "欄", width: "w-24", cell: ({ itemClass }) => itemClass.statementColumn },
        { header: "根拠", width: "w-2/5", wrap: true, cell: ({ itemClass }) => itemClass.note ?? "―" },
      ]}
      fields={[
        { name: "target", label: "項目の指定", type: "select", options: TARGETS, required: true, width: "half" },
        {
          name: "statementColumn",
          label: "欄",
          type: "select",
          options: ["技術", "薬剤等"],
          required: true,
          width: "half",
        },
        procedureField({
          name: "procedureCode",
          label: "診療行為",
          required: true,
          when: (v) => v.target === "診療行為",
          nameOfCode: (code) => rows.find((row) => row.code === code)?.name,
        }),
        {
          name: "sectionCode",
          label: "区分番号（この区分のすべての行為）",
          placeholder: "例：J119",
          required: true,
          when: (v) => v.target === "区分番号",
        },
        {
          name: "equipmentCode",
          label: "特定器材のコード",
          required: true,
          when: (v) => v.target === "特定器材",
        },
        { name: "note", label: "根拠となる取り決め" },
      ]}
      toValues={(row) => ({
        target: targetOf(row),
        [CODE_KEYS[targetOf(row)]]: row.code,
        statementColumn: row.itemClass.statementColumn,
        note: row.itemClass.note ?? "",
      })}
      initial={{ target: TARGETS[0] }}
      onRegister={(values) => save([...others(), toInput(values)])}
      onUpdate={({ id }, values) => save([...others(id), toInput(values)])}
      onRemove={({ id }) => save(others(id))}
    />
  );
}
