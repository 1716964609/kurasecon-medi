"use client";

import { Dialog } from "@base-ui/react/dialog";
import { ChevronLeftIcon, ChevronRightIcon, XIcon } from "lucide-react";
import Image from "next/image";
import { useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

/** 画像の中の、囲む場所。左、上、幅、高さを、画像に対する割合（%）で書く */
type Mark = [left: number, top: number, width: number, height: number];
type Slide = { step: string; title: string; text: string; marks: Mark[] };

/** 一人の外来の患者が、受付から会計まで進む順に並べる。画像は public/intro/ の 1.webp から */
const SLIDES: Slide[] = [
  {
    step: "受付",
    title: "受付すると、\n待合室に入る",
    text: "だれがどこで待っているかが、院内の図で分かります。",
    marks: [[4, 48, 22, 17]],
  },
  {
    step: "診察",
    title: "前回までが、\n左のページにある",
    text: "1 の数値の動きと、2 の前回の計画を見ながら、今日の記録を書きます。",
    marks: [
      [3.5, 34.5, 40, 19.5],
      [55.5, 26, 43.5, 23],
    ],
  },
  {
    step: "オーダー",
    title: "押すだけで、\n今日の紙に写る",
    text: "1 の「写す」を押すと、前回の処方が 2 に入ります。検査も同じです。",
    marks: [
      [33, 46.5, 9.5, 9.5],
      [56.5, 32, 42, 49],
    ],
  },
  {
    step: "部門",
    title: "出した処方が、\n薬剤師に届く",
    text: "1 に届き、2 を押して受け取ります。検査、撮影、リハビリ、食事も同じです。",
    marks: [
      [1.5, 20.5, 69, 18],
      [71, 85.5, 28, 12],
    ],
  },
  {
    step: "会計",
    title: "出した検査が、\n点数になる",
    text: "1 の検査が、2 の点数に変わります。同じ内容を、会計でもう一度入れずに済みます。",
    marks: [
      [5, 31, 39, 20.5],
      [56, 11.5, 43, 86],
    ],
  },
  {
    step: "確認",
    title: "請求の前に、\n気づける",
    text: "1 のように、算定の決まりに合わないところを、理由と一緒に知らせます。",
    marks: [
      [11.5, 31, 52, 37.5],
      [67, 21, 31.5, 17],
    ],
  },
  {
    step: "入院",
    title: "入院も、\n同じつながり",
    text: "投薬、検査、リハビリ、食事が、日ごとの費用になります。",
    marks: [[48.7, 1.5, 39.5, 90]],
  },
];

const FLOW = ["診療録", "オーダー", "各部門", "会計", "レセプト"];

/** これより長く払ったら、次か前に進む（px） */
const SWIPE = 40;

/** 横向きに固定できる端末だけで使う。型の定義にない */
type Lockable = ScreenOrientation & { lock?: (orientation: "landscape") => Promise<void> };

/** できる端末では、全画面の横向きにする。iPhone のブラウザではできないので、中身を横に回して出す */
async function turnSideways() {
  try {
    await document.documentElement.requestFullscreen();
    await (screen.orientation as Lockable).lock?.("landscape");
  } catch {
    // 断られても、回した中身で見られる
  }
}

/**
 * 画面の画像に印を付けて、診療録、オーダー、会計がどうつながるかを見せる（8 枚）。
 * 縦に持っているときは全体を右に 90 度回して出すので、画面の回転を止めている人も、端末を倒せば読める
 */
export function IntroSlides({
  children,
  onFinish,
}: {
  /** 開くボタンの中身 */
  children: React.ReactNode;
  /** 最後の「このまま開く」 */
  onFinish: () => void;
}) {
  const [index, setIndex] = useState(0);
  const start = useRef<{ x: number; y: number } | null>(null);
  const count = SLIDES.length + 1;
  const slide = SLIDES.at(index);
  const move = (by: number) => setIndex((now) => Math.max(0, Math.min(count - 1, now + by)));

  const change = (isOpen: boolean) => {
    if (isOpen) {
      setIndex(0);
      void turnSideways();
    } else if (document.fullscreenElement) {
      void document.exitFullscreen();
    }
  };

  return (
    <Dialog.Root onOpenChange={change}>
      <Dialog.Trigger render={<Button size="lg" />}>{children}</Dialog.Trigger>
      <Dialog.Portal>
        <Dialog.Popup
          className="fixed z-50 flex touch-none overflow-hidden bg-desk outline-none select-none landscape:inset-0 portrait:top-0 portrait:left-full portrait:h-[100dvw] portrait:w-dvh portrait:origin-top-left portrait:rotate-90"
          onKeyDown={({ key }) => (key === "ArrowRight" ? move(1) : key === "ArrowLeft" && move(-1))}
          onPointerDown={({ clientX: x, clientY: y }) => (start.current = { x, y })}
          onPointerUp={({ clientX: x, clientY: y }) => {
            if (!start.current) return;
            // 回して出しているときは、画面の縦の動きが、中身の横の動きになる
            const isTurned = window.matchMedia("(orientation: portrait)").matches;
            const distance = isTurned ? y - start.current.y : x - start.current.x;
            start.current = null;
            if (Math.abs(distance) > SWIPE) move(distance < 0 ? 1 : -1);
          }}
        >
          {slide ? (
            <div className="flex min-w-0 flex-1 items-center justify-center p-3">
              <div
                key={index}
                className="relative aspect-16/10 max-h-full w-full max-w-[calc((100dvh-1.5rem)*1.6)] animate-in duration-300 fade-in-0 portrait:max-w-[calc((100dvw-1.5rem)*1.6)]"
              >
                <Image
                  src={`/intro/${index + 1}.webp`}
                  alt={`${slide.step}の画面`}
                  fill
                  unoptimized
                  priority
                  draggable={false}
                  className="rounded-lg object-cover shadow-raised"
                />
                {slide.marks.map(([left, top, width, height], i) => (
                  <span
                    key={i}
                    aria-hidden
                    className="absolute animate-in rounded-xl border-3 border-marker shadow-[0_0_0_2px_white,inset_0_0_0_2px_white] duration-300 fill-mode-both zoom-in-110 fade-in-0 motion-reduce:animate-none"
                    style={{
                      left: `${left}%`,
                      top: `${top}%`,
                      width: `${width}%`,
                      height: `${height}%`,
                      animationDelay: `${350 + i * 450}ms`,
                    }}
                  >
                    {slide.marks.length > 1 && (
                      <span className="absolute -top-3 -left-3 flex size-6 items-center justify-center rounded-full bg-marker text-sm font-bold text-white ring-2 ring-white">
                        {i + 1}
                      </span>
                    )}
                  </span>
                ))}
              </div>
              {/* 次の画像を先に読む */}
              {index + 1 < SLIDES.length && <link rel="preload" as="image" href={`/intro/${index + 2}.webp`} />}
            </div>
          ) : (
            <div className="flex min-w-0 flex-1 flex-col justify-center gap-6 px-7">
              <p className="font-heading text-2xl font-semibold">一度書けば、請求まで続く</p>
              <ol className="flex flex-wrap items-center gap-x-1 gap-y-2">
                {FLOW.map((name, i) => (
                  <li key={name} className="flex items-center gap-1">
                    {i > 0 && <ChevronRightIcon className="size-4 text-muted-foreground" aria-hidden />}
                    <span className="rounded-lg bg-background px-2.5 py-2 text-sm font-bold whitespace-nowrap shadow-raised">
                      {name}
                    </span>
                  </li>
                ))}
              </ol>
              <p className="text-sm text-muted-foreground">
                医師が書いた指示が、各部門の仕事になり、行ったことが会計と請求の根拠になります。パソコンで開くと、登録もパスワードもなしで、どの職種の画面も試せます。
              </p>
            </div>
          )}

          <section className="relative flex w-60 flex-none flex-col bg-background px-5 pt-12 pb-4 shadow-sheet-right">
            <Dialog.Close
              render={<Button variant="ghost" size="icon" className="absolute top-2 right-2" aria-label="閉じる" />}
            >
              <XIcon />
            </Dialog.Close>
            <Dialog.Title className="sr-only">暮らせこん・メディの紹介</Dialog.Title>
            {slide ? (
              <div
                key={index}
                aria-live="polite"
                className="min-h-0 flex-1 animate-in overflow-y-auto duration-300 fade-in-0"
              >
                <p className="text-xs font-bold text-primary">{slide.step}</p>
                <h2 className="mt-1 font-heading text-xl leading-snug font-semibold whitespace-pre-line">
                  {slide.title}
                </h2>
                <p className="mt-3 text-sm leading-relaxed">{slide.text}</p>
              </div>
            ) : (
              <div className="flex flex-1 flex-col justify-center gap-2.5">
                <Dialog.Close render={<Button size="lg" />} onClick={onFinish}>
                  このまま開く
                </Dialog.Close>
                <Button variant="secondary" size="lg" onClick={() => setIndex(0)}>
                  もう一度見る
                </Button>
              </div>
            )}
            <div className="mt-3 flex items-center justify-between">
              <Button variant="secondary" size="icon" aria-label="前へ" disabled={index === 0} onClick={() => move(-1)}>
                <ChevronLeftIcon />
              </Button>
              <span className="text-sm text-muted-foreground tabular-nums">
                {index + 1} / {count}
              </span>
              <Button
                size="icon"
                aria-label="次へ"
                className={cn(index === count - 1 && "invisible")}
                onClick={() => move(1)}
              >
                <ChevronRightIcon />
              </Button>
            </div>
          </section>
        </Dialog.Popup>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
