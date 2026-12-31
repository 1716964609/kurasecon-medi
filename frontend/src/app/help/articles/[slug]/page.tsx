import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ArticleBody } from "@/features/guide/article-body";
import { AREAS, articleOf, ARTICLES, helpUrl, SCREENS } from "@/guide";
import { cn } from "@/lib/utils";

type Props = PageProps<"/help/articles/[slug]">;

export const generateStaticParams = () => ARTICLES.map(({ slug }) => ({ slug }));

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  return { title: articleOf((await params).slug)?.title };
}

/** S46 ヘルプセンターの説明。左に、同じまとまりの説明を並べる */
export default async function ArticlePage({ params }: Props) {
  const article = articleOf((await params).slug);
  if (!article) notFound();
  const area = AREAS.find((one) => one.id === article.area)!;
  const screens = SCREENS.filter((screen) => article.screens.includes(screen.id));

  return (
    <div className="flex items-start gap-12">
      <nav aria-label={area.name} className="sticky top-26 w-60 flex-none">
        <Link
          href={`/help#${area.id}`}
          className="text-sm text-muted-foreground outline-none hover:underline focus-visible:underline"
        >
          機能から探す
        </Link>
        <p className="mt-1 mb-3 text-lg font-bold">{area.name}</p>
        <ul className="flex flex-col gap-0.5 border-l">
          {ARTICLES.filter((one) => one.area === area.id).map((one) => (
            <li key={one.slug}>
              <Link
                href={helpUrl(one.slug)}
                aria-current={one.slug === article.slug ? "page" : undefined}
                className={cn(
                  "-ml-px block border-l-2 border-transparent py-1.5 pl-4 text-sm leading-snug outline-none hover:text-accent-foreground focus-visible:underline",
                  one.slug === article.slug && "border-tab-line font-bold text-accent-foreground",
                )}
              >
                {one.title}
              </Link>
            </li>
          ))}
        </ul>
      </nav>

      <article className="min-w-0 flex-1 rounded-xl bg-background px-12 py-10 ring-1 ring-border">
        <h1 className="font-heading text-[1.75rem] leading-snug font-semibold">{article.title}</h1>
        <dl className="mt-3 mb-6 flex flex-wrap gap-x-6 gap-y-1 text-sm text-muted-foreground">
          <div className="flex gap-2">
            <dt>行う人</dt>
            <dd className="text-foreground">{article.who.join("、") || "すべての職種"}</dd>
          </div>
          {screens.length > 0 && (
            <div className="flex gap-2">
              <dt>画面</dt>
              <dd className="text-foreground">{screens.map((screen) => screen.name).join("、")}</dd>
            </div>
          )}
        </dl>
        <ArticleBody article={article} className="max-w-[42rem] gap-7" />
      </article>
    </div>
  );
}
