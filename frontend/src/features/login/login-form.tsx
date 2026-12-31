"use client";

import Image from "next/image";
import { TextField } from "@/components/text-field";
import { Button } from "@/components/ui/button";
import type { LoginInput } from "@/lib/api";
import { PRODUCT_NAME } from "@/lib/product";

export const NO_INPUT: LoginInput = { email: "", password: "", otp: "" };

/** S01 の入力欄。本物のログインと、見本の職員でのログインで同じものを使う */
export function LoginForm({
  value,
  disabled,
  notice,
  footer,
  onChange,
  onSubmit,
}: {
  value: LoginInput;
  disabled: boolean;
  notice?: React.ReactNode;
  footer?: React.ReactNode;
  onChange: (value: LoginInput) => void;
  onSubmit: () => void;
}) {
  return (
    <EntranceCard title={PRODUCT_NAME} onSubmit={onSubmit}>
      <TextField
        label="メールアドレス"
        type="email"
        autoComplete="username"
        autoFocus
        value={value.email}
        onChange={(email) => onChange({ ...value, email })}
      />
      <TextField
        label="パスワード"
        type="password"
        autoComplete="current-password"
        value={value.password}
        onChange={(password) => onChange({ ...value, password })}
      />
      <OtpField value={value.otp} onChange={(otp) => onChange({ ...value, otp })} />
      {notice}
      <Button type="submit" size="lg" disabled={disabled}>
        ログイン
      </Button>
      {footer}
      <a
        href="/help"
        target="_blank"
        className="self-center text-xs text-muted-foreground underline underline-offset-3 outline-none hover:text-accent-foreground focus-visible:text-accent-foreground"
      >
        使い方を見る（ヘルプセンター）
      </a>
    </EntranceCard>
  );
}

/** ログインの前の画面で使う、中央の白い枠 */
export function EntranceCard({
  title,
  description,
  onSubmit,
  children,
}: {
  title: string;
  description?: string;
  onSubmit: () => void;
  children: React.ReactNode;
}) {
  return (
    <form
      noValidate
      className="flex w-96 flex-col gap-5 rounded-xl bg-background p-9"
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit();
      }}
    >
      <div className="flex flex-col items-center gap-3 pb-1 text-center">
        <Image src="/logo-small.svg" alt="" width={72} height={72} loading="eager" unoptimized />
        <h1 className="font-heading text-2xl font-semibold">{title}</h1>
        {description && <p className="text-muted-foreground">{description}</p>}
      </div>
      {children}
    </form>
  );
}

export function OtpField({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  return (
    <TextField
      label="ワンタイムパスワード（6 桁）"
      inputMode="numeric"
      autoComplete="one-time-code"
      maxLength={6}
      value={value}
      onChange={onChange}
    />
  );
}
