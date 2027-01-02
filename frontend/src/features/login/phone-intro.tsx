"use client";

import { CheckIcon, LinkIcon, PlayIcon } from "lucide-react";
import Image from "next/image";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { PRODUCT_NAME } from "@/lib/product";
import { cn } from "@/lib/utils";
import { IntroSlides } from "./intro-slides";

/**
 * スマートフォンで開いた人に、ログインの画面より先に出す案内。画面はパソコンとタブレットに合わせてあるので、
 * 紹介を見るか、縮めた画面をこのまま開くかを選んでもらう
 */
export function PhoneIntro({ children }: { children: React.ReactNode }) {
  // 期限が切れて戻ってきた人には、もう一度は出さない
  const isReturning = useSearchParams().has("expired");
  const [isSkipped, setIsSkipped] = useState(false);
  const [isCopied, setIsCopied] = useState(false);
  const isShown = !isSkipped && !isReturning;

  const copy = async () => {
    await navigator.clipboard.writeText(window.location.origin);
    setIsCopied(true);
  };
  const skip = () => {
    setIsSkipped(true);
    window.scrollTo(0, 0);
  };

  return (
    <>
      {isShown && (
        <div className="flex w-full max-w-md flex-col gap-7 sm:hidden">
          <header className="flex flex-col items-center gap-3 text-center">
            <Image src="/logo.svg" alt="" width={64} height={64} priority />
            <h1 className="font-heading text-2xl font-semibold tracking-wide">{PRODUCT_NAME}</h1>
            <p className="text-balance">中小病院向けの電子カルテ、オーダー、レセコンを一つにしたシステムです。</p>
          </header>
          <Image
            src="/intro/cover.webp"
            alt="診察の画面。左のページに前回の記録、右のページに今日の診療録がある"
            width={1080}
            height={675}
            unoptimized
            priority
            className="h-auto w-full rounded-lg shadow-raised"
          />
          <div className="flex flex-col gap-5">
            <div className="flex flex-col gap-1.5">
              <IntroSlides onFinish={skip}>
                <PlayIcon data-icon="inline-start" />
                紹介を見る
              </IntroSlides>
              <p className="text-center text-xs text-muted-foreground">
                8 枚。横向きに出るので、端末を倒して見てください
              </p>
            </div>
            <div className="flex flex-col gap-1.5">
              <Button size="lg" variant="secondary" onClick={skip}>
                このまま開く
              </Button>
              <p className="text-center text-xs text-muted-foreground">
                パソコン向けの画面を縮めて出します。二本の指で広げられます
              </p>
            </div>
          </div>
          <footer className="flex flex-col items-center gap-2 text-center text-xs text-muted-foreground">
            <Button size="sm" variant="ghost" onClick={copy}>
              {isCopied ? <CheckIcon data-icon="inline-start" /> : <LinkIcon data-icon="inline-start" />}
              <span aria-live="polite">{isCopied ? "コピーしました" : "リンクをコピーして、パソコンで開く"}</span>
            </Button>
            <p>個人のプロジェクトです。患者と医療機関は、すべて架空です。</p>
          </footer>
        </div>
      )}
      <div className={cn("contents", isShown && "max-sm:hidden")}>{children}</div>
    </>
  );
}
