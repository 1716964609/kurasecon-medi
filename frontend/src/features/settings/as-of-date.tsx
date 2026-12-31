"use client";

import { useState } from "react";
import { Input } from "@/components/ui/input";
import { useNow } from "@/lib/use-now";

/** その日に使えるものだけが返る一覧で、日付を選ぶ。初めは今日 */
export function useAsOf(title: string) {
  const today = useNow()?.slice(0, 10) ?? "";
  const [chosen, setChosen] = useState("");
  const on = chosen || today;
  return {
    on,
    input: (
      <label className="flex items-center gap-2 text-muted-foreground">
        <Input
          type="date"
          aria-label={`${title}を見る日`}
          className="w-38"
          value={on}
          onChange={(event) => setChosen(event.target.value)}
        />
        に使えるもの
      </label>
    ),
  };
}
