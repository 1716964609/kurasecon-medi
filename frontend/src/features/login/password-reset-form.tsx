"use client";

import { useState } from "react";
import { Notice } from "@/components/notice";
import { TextField } from "@/components/text-field";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import { EntranceCard } from "./login-form";
import { useSubmit } from "@/lib/use-submit";

const REQUEST_PASSWORD_RESET = graphql(`
  mutation RequestPasswordReset($email: String!) {
    requestPasswordReset(email: $email)
  }
`);

const RESET_PASSWORD = graphql(`
  mutation ResetPassword($email: String!, $code: String!, $password: String!) {
    resetPassword(email: $email, code: $code, password: $password)
  }
`);

/** パスワードの再設定（UC-003 の A2）。確認コードを送り、新しいパスワードを決める */
export function PasswordResetForm({
  initialEmail,
  onDone,
  onCancel,
}: {
  initialEmail: string;
  onDone: (email: string) => void;
  onCancel: () => void;
}) {
  const [email, setEmail] = useState(initialEmail);
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [isMailed, setIsMailed] = useState(false);
  const { isSending, error, submit } = useSubmit();

  const send = () =>
    submit(async () => {
      if (!isMailed) {
        await execute(REQUEST_PASSWORD_RESET, { email: email.trim() });
        setIsMailed(true);
        return;
      }
      await execute(RESET_PASSWORD, { email: email.trim(), code: code.trim(), password });
      onDone(email.trim());
    });

  return (
    <EntranceCard
      title="パスワードの再設定"
      description={isMailed ? "メールで届いた確認コードを入れてください。" : "確認コードをメールで送ります。"}
      onSubmit={send}
    >
      <TextField
        label="メールアドレス"
        type="email"
        autoComplete="username"
        autoFocus
        readOnly={isMailed}
        value={email}
        onChange={setEmail}
      />
      {isMailed && (
        <>
          <TextField label="確認コード" autoComplete="off" autoFocus value={code} onChange={setCode} />
          <TextField
            label="新しいパスワード"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={setPassword}
          />
        </>
      )}
      {error && <Notice tone="problem">{error}</Notice>}
      <Button type="submit" size="lg" disabled={isSending}>
        {isMailed ? "パスワードを変える" : "確認コードを送る"}
      </Button>
      <Button variant="ghost" size="sm" onClick={onCancel}>
        ログインに戻る
      </Button>
    </EntranceCard>
  );
}
