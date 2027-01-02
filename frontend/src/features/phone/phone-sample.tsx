import Link from "next/link";
import { buttonVariants } from "@/components/ui/button";

/** バックエンドにつながないとき。スマートフォン向けの画面には、見本のデータがない */
export const PhoneSample = () => (
  <main className="flex flex-1 flex-col items-center justify-center gap-5 px-6 text-center">
    <p>見本のデータでは、パソコン向けの画面だけを見られます。</p>
    <Link href="/reception" className={buttonVariants({ size: "lg" })}>
      パソコン向けの画面を開く
    </Link>
  </main>
);
