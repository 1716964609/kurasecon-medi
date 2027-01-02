import { PaneHost } from "@/components/side-pane";
import { cn } from "@/lib/utils";
import { Cover, PageCurl, Spine } from "./binder";
import { RightSheet } from "./sheets";

/**
 * 作業型の骨組み（screens.md の 2、ui-guidelines.md の 5）。
 * 開いたバインダーの、左の頁に過去の内容、右の頁に今日の内容を置き、右に操作の紙を重ねる。
 * 操作から入力の紙（InPane）を開くと、左の頁を裏へ折り返し、今日の内容と入力を並べる
 */
export function WorkLayout({
  band,
  past,
  children,
  panel,
  panelLabel,
  identity,
  wide = false,
}: {
  /** 患者の帯 */
  band: React.ReactNode;
  past: React.ReactNode;
  children: React.ReactNode;
  panel: React.ReactNode;
  panelLabel: string;
  /** 帯が引っ込んでいる間も出しておく、患者の名前と注意事項。取り違えを防ぐ */
  identity?: React.ReactNode;
  /** 中央に選択欄の多い表を置くとき、左を少し狭くする */
  wide?: boolean;
}) {
  return (
    <PaneHost className="flex min-w-0 flex-1">
      {(slot) => (
        <>
          <Cover className="flex-[2.25_1_0px] pb-2 transition-[flex-grow] duration-250 ease-out group-has-[[data-pane-slot]:not(:empty)]/pane:flex-[1.25_1_0px] motion-reduce:transition-none">
            <div
              className={cn(
                "min-w-91.5 flex-[1_1_0px] transition-[flex-grow,min-width] duration-250 ease-out motion-reduce:transition-none",
                "group-has-[[data-pane-slot]:not(:empty)]/pane:min-w-0 group-has-[[data-pane-slot]:not(:empty)]/pane:overflow-x-clip group-has-[[data-pane-slot]:not(:empty)]/pane:flex-[0_1_0px]",
              )}
            >
              {/* 引っ込む間も、中身の折り返しを変えない */}
              <div className="h-full min-w-91.5 pl-3.5">
                <div className="relative flex h-full flex-col">
                  {band}
                  <div className="paper binder-page @container/past flex min-h-0 flex-1 flex-col pl-7">{past}</div>
                  <PageCurl side="left" />
                </div>
              </div>
            </div>
            <Spine className="group-has-[[data-pane-slot]:not(:empty)]/pane:w-5.5 group-has-[[data-pane-slot]:not(:empty)]/pane:[clip-path:inset(0_-2rem_-1rem_0)]" />
            <div
              className={cn(
                "relative flex flex-[1.25_1_0px] pt-(--binder-tabs)",
                wide ? "min-w-112" : "min-w-102",
                "group-has-[[data-pane-slot]:not(:empty)]/pane:min-w-90",
              )}
            >
              <main className="paper binder-page flex min-w-0 flex-1 rounded-tr-sm">
                <div className="scroll-sheet flex min-w-0 flex-1 flex-col gap-6 py-6 pr-11 pl-10 [--sheet-bottom:1.5rem]">
                  {identity && (
                    <div className="sticky -top-6 z-10 -mt-6 -mr-11 -ml-4 hidden flex-wrap items-center gap-2 border-b border-rule bg-background py-3 pl-4 group-has-[[data-pane-slot]:not(:empty)]/pane:flex">
                      {identity}
                    </div>
                  )}
                  {children}
                </div>
              </main>
              <PageCurl side="right" />
            </div>
          </Cover>
          {slot}
          <RightSheet label={panelLabel} className="-ml-4 w-56">
            {panel}
          </RightSheet>
        </>
      )}
    </PaneHost>
  );
}
