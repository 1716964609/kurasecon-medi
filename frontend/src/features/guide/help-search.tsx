"use client";

import { SearchIcon } from "lucide-react";
import Link from "next/link";
import { useDeferredValue, useState } from "react";
import { helpUrl } from "@/guide";
import { searchArticles } from "@/guide/search";

const MAX_RESULTS = 7;

/** ヘルプセンターの検索。入力した言葉は、どこにも送らない */
export function HelpSearch() {
  const [text, setText] = useState("");
  const [isOpen, setIsOpen] = useState(false);
  const word = useDeferredValue(text.trim());
  const results = word.length >= 2 ? searchArticles(word).slice(0, MAX_RESULTS) : [];

  return (
    <div
      className="relative"
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setIsOpen(false);
      }}
      onKeyDown={(event) => {
        if (event.key === "Escape") setIsOpen(false);
      }}
    >
      <SearchIcon className="absolute top-3 left-3.5 size-4 text-muted-foreground" aria-hidden />
      <input
        type="search"
        aria-label="使い方を探す"
        placeholder="使い方を探す　例：返戻、退院"
        value={text}
        onFocus={() => setIsOpen(true)}
        onChange={(event) => {
          setText(event.target.value);
          setIsOpen(true);
        }}
        className="h-10 w-full rounded-full border border-input bg-background pr-4 pl-10 text-sm outline-none placeholder:text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring"
      />
      {isOpen && word.length >= 2 && (
        <div className="absolute top-full right-0 mt-2 w-110 rounded-xl bg-popover p-2 text-sm ring-1 ring-primary/30">
          {results.length === 0 ? (
            <p className="px-3 py-2.5 text-muted-foreground">見つかりませんでした。別の言葉で探してください。</p>
          ) : (
            <ul>
              {results.map(({ article }) => (
                <li key={article.slug}>
                  <Link
                    href={helpUrl(article.slug)}
                    onClick={() => {
                      setIsOpen(false);
                      setText("");
                    }}
                    className="block rounded-lg px-3 py-2 outline-none hover:bg-secondary focus-visible:bg-secondary"
                  >
                    <span className="block font-medium">{article.title}</span>
                    <span className="line-clamp-1 text-xs text-muted-foreground">{article.lead}</span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
