"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Notice } from "@/components/notice";
import { useFakeStore } from "@/fake/store";
import type { StaffMember } from "@/fake/types";
import { LoginForm, NO_INPUT } from "./login-form";

/** これだけ続けて間違えるとロックする */
const MAX_FAILURES = 3;
const MAX_LOCK_SECONDS = 15 * 60;

/** ロックの長さは、回を重ねるごとに倍になる（UC-003 の A2） */
const lockSeconds = (failures: number) => Math.min(MAX_LOCK_SECONDS, 30 * 2 ** (failures - MAX_FAILURES));

/** バックエンドにつながないときのログイン。見本の職員から選べる */
export function SampleLogin() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const [input, setInput] = useState(NO_INPUT);
  const [error, setError] = useState<string | null>(null);
  const [failures, setFailures] = useState(0);
  const [locked, setLocked] = useState(0);

  useEffect(() => {
    if (locked <= 0) return;
    const timer = setTimeout(() => setLocked(locked - 1), 1000);
    return () => clearTimeout(timer);
  }, [locked]);

  const today = data.now.slice(0, 10);
  const inTenure = (s: StaffMember) => s.joinedOn <= today && (!s.leftOn || s.leftOn >= today);

  function submit() {
    const staff = data.staffMembers.find((s) => s.email === input.email.trim());
    // どれが違うかは、教えない
    if (!staff || !input.password || !/^\d{6}$/.test(input.otp)) {
      const next = failures + 1;
      setFailures(next);
      setInput({ ...input, otp: "" });
      if (next >= MAX_FAILURES) setLocked(lockSeconds(next));
      setError("メールアドレス、パスワード、ワンタイムパスワードのどれかが正しくありません。");
      return;
    }
    if (!inTenure(staff)) {
      setError("在籍期間の外なので、ログインできません。");
      return;
    }
    update(() => ({ currentStaff: staff.name }));
    // 見本では、医事課の職員だけが二つの医療機関に所属している
    router.push(staff.jobType === "医療事務" ? "/institutions" : "/reception");
  }

  function fillSample(staff: StaffMember) {
    setInput({ email: staff.email, password: "sample", otp: "000000" });
    setError(null);
  }

  return (
    <>
      <LoginForm
        value={input}
        disabled={locked > 0}
        onChange={setInput}
        onSubmit={submit}
        notice={
          locked > 0 ? (
            <Notice tone="problem" title="続けて間違えたので、ロックしました">
              あと {locked} 秒で、もう一度試せます。
            </Notice>
          ) : (
            error && <Notice tone="problem">{error}</Notice>
          )
        }
      />
      <section aria-label="見本の職員" className="w-80">
        <h2 className="font-heading text-lg font-semibold">見本の職員</h2>
        <p className="mt-1 mb-3 text-muted-foreground">
          選ぶと、左の欄に入ります。職種によって、できることが変わります。
        </p>
        <ul className="divide-y overflow-hidden rounded-lg bg-background">
          {data.staffMembers.filter(inTenure).map((staff) => (
            <li key={staff.id}>
              <button
                type="button"
                className="flex w-full items-baseline justify-between px-4 py-2.5 text-left outline-none hover:bg-secondary focus-visible:bg-secondary"
                onClick={() => fillSample(staff)}
              >
                <span className="font-medium">{staff.name}</span>
                <span className="text-xs text-muted-foreground">{staff.jobType}</span>
              </button>
            </li>
          ))}
        </ul>
      </section>
    </>
  );
}
