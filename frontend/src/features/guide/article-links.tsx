import { ChevronRightIcon } from "lucide-react";
import type { Article } from "@/guide";

/** 説明の一覧。題名と、いつ使うかを出す */
export function ArticleLinks({ articles, onRead }: { articles: Article[]; onRead: (slug: string) => void }) {
  return (
    <ul className="-mx-2 flex flex-col">
      {articles.map((article) => (
        <li key={article.slug}>
          <button
            type="button"
            onClick={() => onRead(article.slug)}
            className="flex w-full items-center gap-2 rounded-lg px-2 py-2 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
          >
            <span className="min-w-0 flex-1">
              <span className="block font-medium">{article.title}</span>
              <span className="line-clamp-2 text-xs leading-relaxed text-muted-foreground">{article.lead}</span>
            </span>
            <ChevronRightIcon className="size-4 flex-none text-muted-foreground" aria-hidden />
          </button>
        </li>
      ))}
    </ul>
  );
}
