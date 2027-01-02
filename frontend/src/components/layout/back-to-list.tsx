"use client";

import { ChevronLeftIcon } from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { listToReturn, rememberList } from "./last-list";

/** 一覧の画面に置く。見ている間、戻り先を覚え直す */
export function RememberList({ title }: { title: string }) {
  useEffect(() => rememberList(title));
  return null;
}

/** カルテの左上から、開く前の一覧に戻る。一覧から来ていなければ、診察中は外来、ほかは患者に戻る */
export function BackToList({ isVisit }: { isVisit: boolean }) {
  const [{ title, href }] = useState(() => listToReturn(isVisit));
  return (
    <Link
      href={href}
      className="-ml-1.5 flex w-fit items-center gap-0.5 rounded-full pr-2.5 text-xs text-muted-foreground outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
    >
      <ChevronLeftIcon className="size-4" aria-hidden />
      {title}に戻る
    </Link>
  );
}
