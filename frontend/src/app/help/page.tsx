import type { Metadata } from "next";
import Link from "next/link";
import { AREAS, ARTICLES, guideOf, helpUrl, ROLES, roleUrl } from "@/guide";

export const metadata: Metadata = { title: "ヘルプセンター" };

/** S45 ヘルプセンター。仕事の場所か、職種から探す */
export default function HelpPage() {
  return (
    <div className="flex flex-col gap-12">
      <section>
        <h1 className="mb-1.5 font-heading text-[1.75rem] font-semibold">職種から探す</h1>
        <p className="mb-5 text-muted-foreground">一日の流れと、終わったあとにだれへ渡すかが分かります。</p>
        <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3">
          {ROLES.map((role) => (
            <li key={role}>
              <Link
                href={roleUrl(role)}
                className="flex h-full flex-col gap-1 rounded-xl bg-background px-5 py-4 ring-1 ring-border outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
              >
                <span className="font-bold text-accent-foreground">{role}</span>
                <span className="line-clamp-2 text-sm leading-relaxed text-muted-foreground">{guideOf(role).lead}</span>
              </Link>
            </li>
          ))}
        </ul>
      </section>

      <section>
        <h2 className="mb-1.5 font-heading text-[1.75rem] font-semibold">機能から探す</h2>
        <p className="mb-6 text-muted-foreground">
          すべての機能の使い方を、{ARTICLES.length} 件の説明にまとめています。
        </p>
        <div className="gap-10 sm:columns-2 lg:columns-3">
          {AREAS.map((area) => (
            <section key={area.id} id={area.id} className="mb-9 break-inside-avoid">
              <h3 className="text-lg font-bold">{area.name}</h3>
              <p className="mb-2.5 border-b pb-2.5 text-sm text-muted-foreground">{area.lead}</p>
              <ul className="flex flex-col gap-2">
                {ARTICLES.filter((article) => article.area === area.id).map((article) => (
                  <li key={article.slug}>
                    <Link
                      href={helpUrl(article.slug)}
                      className="text-accent-foreground underline-offset-4 outline-none hover:underline focus-visible:underline"
                    >
                      {article.title}
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          ))}
        </div>
      </section>
    </div>
  );
}
