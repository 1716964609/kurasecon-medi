"use client";

import { useEffect, useRef, useState } from "react";
import { cn } from "@/lib/utils";

/** 開いたあとに増えたものの番号。初めから並んでいたものは含まない */
export function useLanded(ids: number[] | undefined) {
  const [known, setKnown] = useState(ids);
  const [landed, setLanded] = useState<number[]>([]);
  if (ids && ids.join() !== known?.join()) {
    setKnown(ids);
    if (known) setLanded(ids.filter((id) => !known.includes(id)));
  }
  return landed;
}

/** 保存したものが、紙の中の書かれた場所に降りてくる。どこに入ったかを、目で追えるようにする */
export function Landing({ isNew, children }: { isNew: boolean; children: React.ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (isNew) ref.current?.scrollIntoView({ block: "nearest" });
  }, [isNew]);
  return (
    <div ref={ref} className={cn(isNew && "landed")}>
      {children}
    </div>
  );
}
