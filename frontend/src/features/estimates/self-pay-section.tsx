"use client";

import { MasterSection } from "@/features/settings/master-section";
import { graphql } from "@/gql";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";

const STANDARDS = graphql(`
  query SelfPayStandards {
    selfPayStandards {
      id
      yenPerPoint
      validFrom
      validTo
    }
  }
`);

const SAVE = graphql(`
  mutation SaveSelfPayStandard($id: Long, $input: SelfPayStandardInput!) {
    saveSelfPayStandard(id: $id, input: $input) {
      id
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteSelfPayStandard($id: Long!) {
    deleteSelfPayStandard(id: $id)
  }
`);

/** 日本の公的な保険がない患者の、1 点の単価（UC-103、BR-479、BR-480） */
export function SelfPaySection() {
  const act = useAction();
  const query = useData(STANDARDS, {});
  return (
    <MasterSection
      title="保険のない患者の単価"
      note="日本の公的な保険があるかどうかだけで決めます。国籍では変えません"
      query={query}
      rows={query.data?.selfPayStandards ?? []}
      nameHeader="1 点の単価"
      nameOf={(row) => formatYen(Number(row.yenPerPoint))}
      columns={[]}
      fields={[{ name: "yenPerPoint", label: "1 点の単価", type: "number", unit: "円", required: true, width: "half" }]}
      needsStart
      toValues={(row) => ({ yenPerPoint: String(Number(row.yenPerPoint)) })}
      onRegister={({ yenPerPoint }, { validFrom, validTo }) =>
        act(SAVE, { id: null, input: { yenPerPoint, validFrom: validFrom!, validTo } })
      }
      onUpdate={(row, { yenPerPoint }) =>
        act(SAVE, { id: row.id, input: { yenPerPoint, validFrom: row.validFrom, validTo: row.validTo } })
      }
      onEnd={(row, lastDay) =>
        act(SAVE, { id: row.id, input: { yenPerPoint: row.yenPerPoint, validFrom: row.validFrom, validTo: lastDay } })
      }
      onRemove={(row) => act(DELETE, { id: row.id })}
    />
  );
}
