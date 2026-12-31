"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import { OCCUPATIONS, PERMISSIONS, type StaffMember } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { SettingsLayout } from "./settings-layout";

const DOCTOR_JOBS = ["医師", "歯科医師"];
const VIEWS = ["在籍中", "退職"] as const;

/** S29 ユーザーと権限（UC-002） */
export function UsersScreen() {
  const { data, update } = useFakeStore();
  const [view, setView] = useState<(typeof VIEWS)[number]>("在籍中");
  const [editing, setEditing] = useState<StaffMember | "招待" | null>(null);
  const [invited, setInvited] = useState<string | null>(null);

  const today = data.now.slice(0, 10);
  const canInvite = data.staffMembers.some((s) => s.name === data.currentStaff && s.permissions.includes("職員の招待"));
  const isLeft = (staff: StaffMember) => staff.leftOn !== undefined && staff.leftOn < today;
  const rows = data.staffMembers.filter((s) => isLeft(s) === (view === "退職"));
  const staff = editing === "招待" ? null : editing;
  const isDoctor = staff ? DOCTOR_JOBS.includes(staff.jobType) : undefined;

  function save(values: FormValues) {
    const fields = {
      name: values.name,
      kana: values.kana,
      jobType: values.jobType,
      permissions: (values.permissions ? values.permissions.split(SEPARATOR) : []) as StaffMember["permissions"],
      joinedOn: values.joinedOn,
      leftOn: values.leftOn || undefined,
    };
    update((d) => ({
      staffMembers: staff
        ? d.staffMembers.map((s) => (s.id === staff.id ? { ...s, ...fields } : s))
        : [
            ...d.staffMembers,
            {
              ...fields,
              id: nextId(d.staffMembers),
              role: DOCTOR_JOBS.includes(values.jobType) ? "医師" : "職員",
              email: values.email,
            },
          ],
      // 氏名を直すと、ログイン中の表示も新しい氏名になる（UC-002 の A2）
      currentStaff: staff && staff.name === d.currentStaff ? values.name : d.currentStaff,
    }));
    setInvited(staff ? null : values.email);
    setEditing(null);
  }

  return (
    <SettingsLayout current="ユーザーと権限">
      <ScreenTitle title="ユーザーと権限" note={`${rows.length}人`}>
        <Chips label="表示" options={VIEWS} value={view} onChange={setView} />
        <Button className="font-bold" disabled={!canInvite} onClick={() => setEditing("招待")}>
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
          {invited} に招待メールを送ったことにしました（見本なので、実際には送りません）。
        </Notice>
      )}
      <DataTable
        rows={rows}
        title={(s) => s.name}
        titleHeader="氏名"
        detail={(s) => s.kana}
        empty={`${view}の職員はいません。`}
        columns={[
          {
            header: "ロール",
            width: "w-20",
            cell: (s) => <Badge variant={s.role === "医師" ? "accent" : "secondary"}>{s.role}</Badge>,
          },
          { header: "職種", width: "w-32", cell: (s) => s.jobType },
          { header: "メールアドレス", width: "w-44", cell: (s) => s.email },
          { header: "権限", width: "w-1/4", wrap: true, cell: (s) => s.permissions.join("、") || "―" },
          {
            header: "在籍",
            width: "w-36",
            cell: (s) => `${formatShortDate(s.joinedOn)}～${s.leftOn ? formatShortDate(s.leftOn) : ""}`,
          },
          {
            header: "操作",
            width: "w-18",
            cell: (s) => (
              <Button
                variant="ghost"
                size="xs"
                className="text-info hover:text-info"
                aria-label={`${s.name}を直す`}
                disabled={!canInvite}
                onClick={() => setEditing(s)}
              >
                直す
              </Button>
            ),
          },
        ]}
      />
      {editing && (
        <FormDialog
          open
          wide
          onOpenChange={(open) => !open && setEditing(null)}
          title={staff ? "職員を直す" : "職員を招待"}
          description={
            staff
              ? "メールアドレスは変えられません。医師と、ほかの職種の間で変わるときは、アカウントを作り直します。"
              : "一人に一つのアカウントを作ります。"
          }
          fields={[
            { name: "name", label: "氏名", required: true, width: "half" },
            { name: "kana", label: "読み", required: true, width: "half" },
            { name: "email", label: "メールアドレス", type: "email", required: true, width: "half", disabled: !!staff },
            {
              name: "jobType",
              label: "職種",
              type: "select",
              options: OCCUPATIONS.filter((job) => isDoctor === undefined || DOCTOR_JOBS.includes(job) === isDoctor),
              required: true,
              width: "half",
            },
            {
              name: "narcoticLicense",
              label: "麻薬施用者免許番号（空なら麻薬を処方できない）",
              when: (v) => DOCTOR_JOBS.includes(v.jobType),
            },
            { name: "permissions", label: "権限", type: "multi", options: PERMISSIONS },
            { name: "joinedOn", label: "入職日", type: "date", required: true, width: "half" },
            { name: "leftOn", label: "退職日", type: "date", width: "half", when: () => !!staff },
          ]}
          initial={
            staff
              ? {
                  name: staff.name,
                  kana: staff.kana,
                  email: staff.email,
                  jobType: staff.jobType,
                  permissions: staff.permissions.join(SEPARATOR),
                  narcoticLicense: staff.narcoticLicense ?? "",
                  joinedOn: staff.joinedOn,
                  leftOn: staff.leftOn ?? "",
                }
              : { joinedOn: today }
          }
          validate={({ email, joinedOn, leftOn }) => ({
            email: !/^[^@\s]+@[^@\s]+$/.test(email)
              ? "メールアドレスの形にしてください。"
              : data.staffMembers.some((s) => s.id !== staff?.id && s.email === email)
                ? "このメールアドレスは、もう使われています。"
                : undefined,
            leftOn: leftOn && leftOn < joinedOn ? "入職日より前にはできません。" : undefined,
          })}
          note={({ leftOn }) =>
            leftOn && <Notice tone="info">退職日の次の日からログインできなくなります。書いた記録は残ります。</Notice>
          }
          action={staff ? "保存" : "招待する"}
          onSave={save}
        />
      )}
    </SettingsLayout>
  );
}
