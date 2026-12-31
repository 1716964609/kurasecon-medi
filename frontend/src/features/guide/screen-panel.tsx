import { Button } from "@/components/ui/button";
import { articlesOn, requireArticle, screenAt, type Role } from "@/guide";
import { GuideBlock } from "./article-body";
import { ArticleLinks } from "./article-links";

/** 今いる画面でできること。自分の職種の仕事を先に出す */
export function ScreenPanel({
  pathname,
  role,
  onRead,
  onAsk,
}: {
  pathname: string;
  role: Role | undefined;
  onRead: (slug: string) => void;
  onAsk: () => void;
}) {
  const screen = screenAt(pathname);
  const { mine, others } = screen ? articlesOn(screen.id, role) : { mine: [], others: [] };

  return (
    <div className="flex flex-col gap-5">
      <div>
        <p className="text-xs text-muted-foreground">今いる画面</p>
        <h2 className="font-heading text-lg font-semibold">{screen?.name ?? "この画面"}</h2>
      </div>
      {mine.length > 0 && (
        <GuideBlock title={role ? `${role}が行うこと` : "ここで行うこと"}>
          <ArticleLinks articles={mine} onRead={onRead} />
        </GuideBlock>
      )}
      {others.length > 0 && (
        <GuideBlock title={mine.length > 0 ? "ほかの職種が行うこと" : "ここは、ほかの職種が主に使う画面です"}>
          <ArticleLinks articles={others} onRead={onRead} />
        </GuideBlock>
      )}
      <GuideBlock title="どの画面でも">
        <ArticleLinks articles={[requireArticle("screen"), requireArticle("handover")]} onRead={onRead} />
      </GuideBlock>
      <Button variant="secondary" onClick={onAsk}>
        探しているものがないときは、AI に聞く
      </Button>
    </div>
  );
}
