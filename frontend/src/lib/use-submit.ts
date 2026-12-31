import { useState } from "react";
import { ApiError } from "@/lib/api";

/**
 * 送信中は二重に送らず、断られた理由を持つ。
 * 確かめれば続けられる注意（NEEDS_CONFIRMATION）で断られたときは、次に送るときの acceptsWarnings が true になる。
 */
export function useSubmit() {
  const [isSending, setIsSending] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const needsConfirmation = refusal?.code === "NEEDS_CONFIRMATION";

  async function submit(action: (acceptsWarnings: boolean) => unknown) {
    if (isSending) return;
    setIsSending(true);
    setRefusal(null);
    try {
      await action(needsConfirmation);
    } catch (cause) {
      if (!(cause instanceof ApiError)) throw cause;
      setRefusal(cause);
    } finally {
      setIsSending(false);
    }
  }

  /** 入力を変えたら、前の注意を確かめたことにはしない */
  const clear = () => setRefusal(null);

  return {
    isSending,
    error: refusal?.message ?? null,
    reasons: refusal?.reasons ?? [],
    needsConfirmation,
    submit,
    clear,
  };
}
