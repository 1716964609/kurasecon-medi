"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { StaffSettingsQuery } from "@/gql/graphql";
import { formatPeriod } from "@/lib/format";
import { useDepartments } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { numberOrNull, numberText, textOrNull } from "./master-values";
import { useCan } from "./permissions";
import { SettingsLayout } from "./settings-layout";

const STAFF = graphql(`
  query StaffSettings {
    staffMembers {
      permissions
      staff {
        id
        name
        kana
        email
        role
        occupation
        departmentId
        narcoticLicenseNumber
        joinedOn
        retiredOn
      }
    }
    doctorOccupations: occupations(role: "医師")
    otherOccupations: occupations(role: "職員")
  }
`);

const INVITE = graphql(`
  mutation InviteStaff($input: StaffInput!) {
    inviteStaff(input: $input) {
      id
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateStaff($id: Long!, $input: StaffChangeInput!) {
    updateStaff(staffId: $id, input: $input) {
      id
    }
  }
`);

const DELETE_ACCOUNT = graphql(`
  mutation DeleteStaffAccount($id: Long!) {
    deleteStaffAccount(staffId: $id) {
      id
    }
  }
`);

const GRANT = graphql(`
  mutation GrantPermission($id: Long!, $permission: StaffPermissionPermission!) {
    grantPermission(staffId: $id, permission: $permission) {
      permissions
    }
  }
`);

const REVOKE = graphql(`
  mutation RevokePermission($id: Long!, $permission: StaffPermissionPermission!) {
    revokePermission(staffId: $id, permission: $permission) {
      permissions
    }
  }
`);

type Member = StaffSettingsQuery["staffMembers"][number];
type Permission = Member["permissions"][number];
type Dialog = { kind: "招待" } | { kind: "直す" | "権限" | "削除"; member: Member };

const PERMISSIONS: Permission[] = ["職員の招待", "マスター編集", "定期処方締切の設定"];
const VIEWS = ["在籍中", "退職"] as const;

/** S29 ユーザーと権限（UC-002） */
export function UsersScreen() {
  const query = useData(STAFF, {});
  const act = useAction();
  const canInvite = useCan("職員の招待");
  const today = useNow()?.slice(0, 10) ?? "";
  const [view, setView] = useState<(typeof VIEWS)[number]>("在籍中");
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [invited, setInvited] = useState<string | null>(null);
  const close = () => setDialog(null);
  const isRetired = ({ staff }: Member) => staff.retiredOn !== null && staff.retiredOn < today;
  const members = (query.data?.staffMembers ?? []).filter((member) => isRetired(member) === (view === "退職"));

  return (
    <SettingsLayout current="ユーザーと権限">
      <ScreenTitle title="ユーザーと権限" note={`${members.length}人`}>
        <Chips label="表示" options={VIEWS} value={view} onChange={setView} />
        <Button className="font-bold" disabled={!canInvite} onClick={() => setDialog({ kind: "招待" })}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          職員を招待
        </Button>
      </ScreenTitle>
      {!canInvite && (
        <Notice tone="info" className="mb-4">
          見るだけです。変えるには「職員の招待」の権限が要ります。
        </Notice>
      )}
      {invited && (
        <Notice tone="done" className="mb-4">
          {invited} に招待メールを送りました。本人がパスワードを決めると、使えるようになります。
        </Notice>
      )}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={members.map((member) => ({ id: String(member.staff.id), member }))}
            title={({ member }) => member.staff.name}
            titleHeader="氏名"
            detail={({ member }) => member.staff.kana}
            empty={`${view}の職員はいません。`}
            columns={[
              {
                header: "職種",
                width: "w-32",
                cell: ({ member: { staff } }) => (
                  <Badge variant={staff.role === "医師" ? "accent" : "secondary"}>
                    {staff.occupation ?? staff.role}
                  </Badge>
                ),
              },
              { header: "メールアドレス", width: "w-52", wrap: true, cell: ({ member }) => member.staff.email },
              {
                header: "権限",
                width: "w-36",
                wrap: true,
                cell: ({ member }) => member.permissions.join(SEPARATOR) || "―",
              },
              {
                header: "在籍",
                width: "w-36",
                cell: ({ member: { staff } }) =>
                  staff.joinedOn || staff.retiredOn ? formatPeriod(staff.joinedOn, staff.retiredOn) : "―",
              },
              {
                header: "操作",
                width: "w-36",
                cell: ({ member }) => (
                  <span className="flex gap-0.5">
                    {(["直す", "権限", "削除"] as const).map((kind) => (
                      <Button
                        key={kind}
                        variant="ghost"
                        size="xs"
                        className={
                          kind === "削除" ? "text-muted-foreground hover:text-problem" : "text-info hover:text-info"
                        }
                        aria-label={`${member.staff.name}の${kind === "直す" ? "内容を直す" : kind === "権限" ? "権限を変える" : "アカウントを削除する"}`}
                        disabled={!canInvite}
                        onClick={() => setDialog({ kind, member })}
                      >
                        {kind}
                      </Button>
                    ))}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>

      {(dialog?.kind === "招待" || dialog?.kind === "直す") && (
        <StaffDialog
          staff={dialog.kind === "直す" ? dialog.member.staff : null}
          occupations={{ 医師: query.data?.doctorOccupations ?? [], 職員: query.data?.otherOccupations ?? [] }}
          today={today}
          onClose={close}
          onInvited={setInvited}
        />
      )}
      {dialog?.kind === "権限" && <PermissionDialog member={dialog.member} onClose={close} />}
      <ConfirmDialog
        open={dialog?.kind === "削除"}
        onOpenChange={close}
        title="アカウントを削除しますか"
        description={
          dialog?.kind === "削除" &&
          `${dialog.member.staff.name}さんは、今日からログインできなくなります。書いた記録は残ります。`
        }
        action="削除する"
        onConfirm={() => dialog?.kind === "削除" && act(DELETE_ACCOUNT, { id: dialog.member.staff.id })}
      />
    </SettingsLayout>
  );
}

function StaffDialog({
  staff,
  occupations,
  today,
  onClose,
  onInvited,
}: {
  staff: Member["staff"] | null;
  occupations: Record<Member["staff"]["role"], string[]>;
  today: string;
  onClose: () => void;
  onInvited: (email: string | null) => void;
}) {
  const act = useAction();
  const departments = useDepartments(today);
  const roleOf = (occupation: string) => (occupations.医師.includes(occupation) ? "医師" : "職員");
  const isDoctor = (v: FormValues) => (staff ? staff.role : roleOf(v.occupation)) === "医師";
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={staff ? "職員の内容を直す" : "職員を招待"}
      description={
        staff
          ? "医師と、ほかの職種の間で変わるときは、アカウントを作り直します。氏名を直すと、過去の記録の表示も変わります。"
          : "一人に一つのアカウントを作ります。権限は、招待した後に付けます。"
      }
      fields={[
        { name: "name", label: "氏名", required: true, width: "half" },
        { name: "kana", label: "読み", width: "half" },
        { name: "email", label: "メールアドレス", type: "email", required: true, width: "half", disabled: !!staff },
        {
          name: "occupation",
          label: "職種",
          type: "select",
          options: staff ? occupations[staff.role] : [...occupations.医師, ...occupations.職員],
          required: true,
          width: "half",
        },
        { name: "departmentId", label: "診療科", type: "select", options: departments, width: "half", when: isDoctor },
        {
          name: "narcoticLicenseNumber",
          label: "麻薬施用者免許番号（処方に必要）",
          width: "half",
          when: isDoctor,
        },
        { name: "joinedOn", label: "入職日", type: "date", width: "half" },
        { name: "retiredOn", label: "退職日", type: "date", width: "half", when: () => !!staff },
      ]}
      initial={
        staff
          ? {
              name: staff.name,
              kana: staff.kana ?? "",
              email: staff.email,
              occupation: staff.occupation ?? "",
              departmentId: numberText(staff.departmentId),
              narcoticLicenseNumber: staff.narcoticLicenseNumber ?? "",
              joinedOn: staff.joinedOn ?? "",
              retiredOn: staff.retiredOn ?? "",
            }
          : { joinedOn: today }
      }
      note={({ retiredOn }) =>
        retiredOn && <Notice tone="info">退職日の次の日からログインできなくなります。書いた記録は残ります。</Notice>
      }
      action={staff ? "保存" : "招待する"}
      onSave={async (values) => {
        const input = {
          name: values.name,
          kana: textOrNull(values.kana),
          occupation: values.occupation,
          departmentId: numberOrNull(values.departmentId),
          narcoticLicenseNumber: textOrNull(values.narcoticLicenseNumber),
          joinedOn: textOrNull(values.joinedOn),
        };
        if (staff) await act(UPDATE, { id: staff.id, input: { ...input, retiredOn: textOrNull(values.retiredOn) } });
        else await act(INVITE, { input: { ...input, email: values.email, role: roleOf(values.occupation) } });
        onInvited(staff ? null : values.email);
        onClose();
      }}
    />
  );
}

function PermissionDialog({ member: { staff, permissions }, onClose }: { member: Member; onClose: () => void }) {
  const act = useAction();
  // 定期処方の締切の権限は、医師だけが付けられる（BR-003）。外すことは、ほかの人もできる
  const isDoctor = useMe()?.staff.role === "医師";
  const choices = PERMISSIONS.filter(
    (permission) => isDoctor || permission !== "定期処方締切の設定" || permissions.includes(permission),
  );
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${staff.name}さんの権限`}
      fields={[{ name: "permissions", label: "権限", type: "multi", options: choices }]}
      initial={{ permissions: permissions.join(SEPARATOR) }}
      note={() =>
        !isDoctor && <p className="text-muted-foreground">「定期処方締切の設定」は、医師だけが付けられます。</p>
      }
      onSave={async (values) => {
        const chosen = values.permissions.split(SEPARATOR);
        for (const permission of choices) {
          const has = permissions.includes(permission);
          if (chosen.includes(permission) && !has) await act(GRANT, { id: staff.id, permission });
          if (!chosen.includes(permission) && has) await act(REVOKE, { id: staff.id, permission });
        }
        onClose();
      }}
    />
  );
}
