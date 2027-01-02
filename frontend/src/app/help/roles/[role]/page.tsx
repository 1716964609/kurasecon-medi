import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { NextPeople, Pairs } from "@/features/guide/article-body";
import { guideOf, helpUrl, requireArticle, ROLE_SLUGS, roleOfSlug, ROLES, roleUrl } from "@/guide";
import { cn } from "@/lib/utils";

type Props = PageProps<"/help/roles/[role]">;

export const generateStaticParams = () => ROLES.map((role) => ({ role: ROLE_SLUGS[role] }));

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  return { title: `${roleOfSlug((await params).role) ?? ""}の仕事の流れ` };
}

/** S45 の職種ごとのページ。一日の流れと、渡す相手、聞く相手 */
export default async function RolePage({ params }: Props) {
  const role = roleOfSlug((await params).role);
  if (!role) notFound();
  const guide = guideOf(role);

  return (
    <div className="flex items-start gap-12">
      <nav aria-label="職種" className="sticky top-26 w-60 flex-none">
        <p className="mb-3 text-lg font-bold">職種</p>
        <ul className="flex flex-col gap-0.5 border-l">
          {ROLES.map((name) => (
            <li key={name}>
              <Link
                href={roleUrl(name)}
                aria-current={name === role ? "page" : undefined}
                className={cn(
                  "-ml-px block border-l-2 border-transparent py-1.5 pl-4 text-sm outline-none hover:text-accent-foreground focus-visible:underline",
                  name === role && "border-tab-line font-bold text-accent-foreground",
                )}
              >
                {name}
              </Link>
            </li>
          ))}
        </ul>
      </nav>

      <article className="flex min-w-0 flex-1 flex-col gap-10 rounded-xl bg-background px-12 py-10 leading-relaxed ring-1 ring-border">
        <header>
          <h1 className="mb-3 font-heading text-[1.75rem] font-semibold">{role}の仕事の流れ</h1>
          <p className="max-w-[42rem]">{guide.lead}</p>
        </header>

        <section>
          <h2 className="mb-5 text-lg font-bold">ふだんの流れ</h2>
          <ol className="flex flex-col">
            {guide.flow.map(({ when, article: slug, tip }) => {
              const article = requireArticle(slug);
              return (
                <li key={when} className="group grid grid-cols-[5.5rem_1fr] gap-3 sm:grid-cols-[9rem_1fr] sm:gap-6">
                  <p className="border-r-2 border-accent pt-0.5 pr-2.5 text-right sm:pr-5 text-sm text-muted-foreground">
                    {when}
                  </p>
                  <div className="flex max-w-[34rem] flex-col gap-2 pb-8 group-last:pb-0">
                    <Link
                      href={helpUrl(slug)}
                      className="self-start font-bold text-accent-foreground underline decoration-accent decoration-2 underline-offset-4 outline-none hover:decoration-tab-line focus-visible:ring-2 focus-visible:ring-ring"
                    >
                      {article.title}
                    </Link>
                    <p>{tip}</p>
                    {article.next && <NextPeople next={article.next} />}
                  </div>
                </li>
              );
            })}
          </ol>
        </section>

        <section className="max-w-[42rem]">
          <h2 className="mb-3 text-lg font-bold">困ったときに聞く相手</h2>
          <Pairs items={guide.ask.map(({ trouble, to }) => [trouble, to])} />
        </section>
      </article>
    </div>
  );
}
