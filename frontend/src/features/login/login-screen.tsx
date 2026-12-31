"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { Notice } from "@/components/notice";
import { Button, buttonVariants } from "@/components/ui/button";
import { login, loginAsDemo } from "@/lib/api";
import { openFresh } from "@/lib/navigation";
import { DemoLogin } from "./demo-login";
import { LoginForm, NO_INPUT } from "./login-form";
import { PasswordResetForm } from "./password-reset-form";
import { useSubmit } from "@/lib/use-submit";

/** S01 ログイン（UC-003）。バックエンドが本人を確かめる。[demoOccupations] は、入力しないで試せる職種 */
export function LoginScreen({ demoOccupations }: { demoOccupations: string[] }) {
  const isExpired = useSearchParams().has("expired");
  const [input, setInput] = useState(NO_INPUT);
  const [isResetting, setIsResetting] = useState(false);
  const [wasReset, setWasReset] = useState(false);
  const { isSending, error, submit } = useSubmit();

  if (isResetting) {
    return (
      <PasswordResetForm
        initialEmail={input.email}
        onDone={(email) => {
          setInput({ ...NO_INPUT, email });
          setWasReset(true);
          setIsResetting(false);
        }}
        onCancel={() => setIsResetting(false)}
      />
    );
  }

  const send = () =>
    submit(async () => {
      try {
        const { needsInstitution } = await login({ ...input, email: input.email.trim() });
        openFresh(needsInstitution ? "/institutions" : "/reception");
      } catch (cause) {
        setInput({ ...input, otp: "" });
        throw cause;
      }
    });

  return (
    <LoginForm
      value={input}
      disabled={isSending}
      onChange={setInput}
      onSubmit={send}
      notice={
        error ? (
          <Notice tone="problem">{error}</Notice>
        ) : wasReset ? (
          <Notice tone="done">パスワードを変えました。新しいパスワードでログインしてください。</Notice>
        ) : (
          isExpired && <Notice tone="info">ログインの期限が切れました。もう一度ログインしてください。</Notice>
        )
      }
      footer={
        <>
          <div className="flex justify-center gap-2">
            <Button variant="ghost" size="sm" onClick={() => setIsResetting(true)}>
              パスワードを忘れた
            </Button>
            <Link href="/invitation" className={buttonVariants({ variant: "ghost", size: "sm" })}>
              招待メールが届いた
            </Link>
          </div>
          {demoOccupations.length > 0 && (
            <DemoLogin
              occupations={demoOccupations}
              disabled={isSending}
              onSelect={(occupation) =>
                submit(async () => {
                  await loginAsDemo(occupation);
                  openFresh("/reception");
                })
              }
            />
          )}
        </>
      }
    />
  );
}
