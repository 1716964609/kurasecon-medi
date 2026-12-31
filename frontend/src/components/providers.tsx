"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useState } from "react";
import { ApiError } from "@/lib/api";

/** 読んだ内容はメモリだけに置く。ページを読み直すと消える（NFR-021） */
export function Providers({ children }: { children: React.ReactNode }) {
  const [client] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            // 業務上の理由で断られたものは、やり直しても変わらない
            retry: (count, error) => count < 2 && error instanceof ApiError && error.code === "UNAVAILABLE",
          },
        },
      }),
  );
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
