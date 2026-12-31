import Link from "next/link";
import { buttonVariants } from "@/components/ui/button";

/** URL の番号に合うものがないときに出す */
export function NotFoundMessage({ message, href, back }: { message: string; href: string; back: string }) {
  return (
    <main className="flex flex-1 flex-col items-center justify-center gap-4">
      <p>{message}</p>
      <Link href={href} className={buttonVariants({ variant: "secondary" })}>
        {back}
      </Link>
    </main>
  );
}
