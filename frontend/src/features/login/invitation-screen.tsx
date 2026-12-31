"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Notice } from "@/components/notice";
import { TextField } from "@/components/text-field";
import { Button, buttonVariants } from "@/components/ui/button";
import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import { EntranceCard, OtpField } from "./login-form";
import { useSubmit } from "@/lib/use-submit";

const ACCEPT_INVITATION = graphql(`
  mutation AcceptInvitation($email: String!, $invitationCode: String!, $password: String!) {
    acceptInvitation(email: $email, invitationCode: $invitationCode, password: $password)
  }
`);

const ACTIVATE_ACCOUNT = graphql(`
  mutation ActivateAccount($email: String!, $otp: String!) {
    activateAccount(email: $email, otp: $otp)
  }
`);

/** S39 招待の受け取り（UC-002 の手順 3、4）。パスワードを決め、ワンタイムパスワードのアプリを登録する */
export function InvitationScreen() {
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  /** アプリに登録する鍵。この画面にだけ出し、保存しない */
  const [secret, setSecret] = useState<string | null>(null);
  const [otp, setOtp] = useState("");
  const [isActive, setIsActive] = useState(false);
  const { isSending, error, submit } = useSubmit();

  if (isActive) {
    return (
      <EntranceCard
        title="使えるようになりました"
        description="決めたパスワードと、アプリのワンタイムパスワードでログインしてください。"
        onSubmit={() => router.push("/login")}
      >
        <Button type="submit" size="lg">
          ログインへ
        </Button>
      </EntranceCard>
    );
  }

  if (secret) {
    return (
      <EntranceCard
        title="アプリの登録"
        description="ワンタイムパスワードのアプリに、次の鍵を登録してください。"
        onSubmit={() =>
          submit(async () => {
            await execute(ACTIVATE_ACCOUNT, { email: email.trim(), otp });
            setIsActive(true);
          })
        }
      >
        <p className="rounded-lg bg-muted px-4 py-3 text-center font-mono break-all select-all">{secret}</p>
        <OtpField value={otp} onChange={setOtp} />
        {error && <Notice tone="problem">{error}</Notice>}
        <Button type="submit" size="lg" disabled={isSending}>
          確かめて始める
        </Button>
      </EntranceCard>
    );
  }

  return (
    <EntranceCard
      title="招待の受け取り"
      description="メールで届いた確認コードを入れ、パスワードを決めてください。"
      onSubmit={() =>
        submit(async () => {
          const variables = { email: email.trim(), invitationCode: code.trim(), password };
          const data = await execute(ACCEPT_INVITATION, variables);
          setSecret(data.acceptInvitation);
        })
      }
    >
      <TextField
        label="メールアドレス"
        type="email"
        autoComplete="username"
        autoFocus
        value={email}
        onChange={setEmail}
      />
      <TextField label="確認コード" autoComplete="off" value={code} onChange={setCode} />
      <TextField
        label="パスワード"
        type="password"
        autoComplete="new-password"
        value={password}
        onChange={setPassword}
      />
      {error && <Notice tone="problem">{error}</Notice>}
      <Button type="submit" size="lg" disabled={isSending}>
        次へ
      </Button>
      <Link href="/login" className={buttonVariants({ variant: "ghost", size: "sm" })}>
        ログインに戻る
      </Link>
    </EntranceCard>
  );
}
