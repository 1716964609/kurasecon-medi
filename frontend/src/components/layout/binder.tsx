import { cn } from "@/lib/utils";

/**
 * カルテを綴じたバインダー。表紙、綴じ金具、紙の重なりを、上から少し手前に傾けて見た形で描く。
 * 光はいつも左上から当てる。影の向きと明るい側を、どの部品でもそろえる
 */

/** 表紙。上の縁から見出しの紙が出るので、その分を空ける */
export function Cover({ className, children }: { className?: string; children: React.ReactNode }) {
  return <div className={cn("binder-cover flex min-w-0", className)}>{children}</div>;
}

/** 綴じ目の近くで、紙が下へ曲がっていく影。中身の上に薄く重ねる */
export function PageCurl({ side }: { side: "left" | "right" }) {
  return (
    <span
      aria-hidden
      className={cn(
        "pointer-events-none absolute bottom-0 z-10 w-32 from-page-curl via-page-curl/10 via-20% to-transparent to-90%",
        side === "left" ? "right-0 bg-linear-to-l" : "left-0 bg-linear-to-r",
        "top-(--binder-tabs)",
      )}
    />
  );
}

/** 下に重なっている紙の端。今より前の診察が多いほど、左の束が厚くなる */
export function PageStack({ pages }: { pages: number }) {
  return (
    <span
      aria-hidden
      className="binder-stack absolute right-full bottom-0 top-[calc(var(--binder-tabs)+2px)] transition-[width]"
      style={{ width: `${Math.min(pages, 5) * 2}px` }}
    />
  );
}

const RINGS = [0, 1, 2];

/** 左の頁を裏へ折り返したバインダー。1 枚だけを広く使う画面に置く */
export function FoldedCover({ children }: { children: React.ReactNode }) {
  return (
    <Cover className="flex-1 overflow-hidden pb-2">
      <Spine className={FOLDED} />
      <div className="relative flex min-w-0 flex-1 flex-col">
        {children}
        <PageCurl side="right" />
      </div>
    </Cover>
  );
}

/** 折り返したときの綴じ目の見え方 */
const FOLDED = "w-5.5 [clip-path:inset(0_-2rem_-1rem_0)]";

/** 綴じ目。左の頁を裏へ折り返したときは、右の半分だけが残る */
export function Spine({ className }: { className?: string }) {
  return (
    <div aria-hidden className={cn("pointer-events-none relative z-20 w-10 flex-none", className)}>
      <div className="absolute inset-y-0 right-0 w-10">
        <div className="binder-lining absolute inset-x-0 top-[calc(var(--binder-tabs)-0.125rem)] -bottom-2">
          <div className="binder-rail absolute inset-y-2.5 left-3 w-4">
            <i className="binder-rivet absolute top-2 left-1 size-2" />
            <i className="binder-rivet absolute bottom-2 left-1 size-2" />
          </div>
        </div>
        <RingParts />
        {["top-[16%]", "bottom-[8%]"].map((place) => (
          <div key={place} className={cn("absolute left-1/2 flex -translate-x-1/2 flex-col gap-3.5", place)}>
            {RINGS.map((ring) => (
              <Ring key={ring} />
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}

const ARCH = "M-33 2 C-33 -15 -18 -23 0 -23 S33 -15 33 2";

/** 左右の頁の穴を通る、鋼の輪。手前に傾けて見るので、高いところほど上にずれて見える */
function Ring() {
  return (
    <svg viewBox="-48 -34 96 54" className="h-13.5 w-24 overflow-visible">
      <use href="#binder-hole" x="-33" />
      <use href="#binder-hole" x="33" />
      {/* 紙と金具に落ちる影 */}
      <path
        d="M-32 1 C-26 -6 -14 -7 2 -6 S31 -2 35 3"
        transform="translate(2 7)"
        filter="url(#binder-blur)"
        className="fill-none stroke-[#1a0f30]/42 stroke-6 [stroke-linecap:round]"
      />
      <g className="fill-none">
        <path d={ARCH} stroke="url(#binder-edge)" strokeWidth="6.6" />
        <path d={ARCH} stroke="url(#binder-steel)" strokeWidth="5.2" />
        <path
          d="M-32.2 1 C-32 -15.6 -18 -23.9 0 -23.9 S32 -15.6 32.2 1"
          stroke="url(#binder-shine)"
          strokeWidth="1.7"
        />
        {/* 二つの輪の合わせ目 */}
        <path d="M0 -26.2 L-1.1 -24 L1.1 -22.2 L0 -19.8" stroke="#3b3446" strokeWidth="0.8" />
      </g>
      <use href="#binder-sink" x="-33" />
      <use href="#binder-sink" x="33" />
    </svg>
  );
}

/** 輪の全部で共に使う、色と形 */
function RingParts() {
  const along = { gradientUnits: "userSpaceOnUse", x1: -36, x2: 36, y1: 0, y2: 0 } as const;
  return (
    <svg className="absolute size-0">
      <defs>
        <radialGradient id="binder-depth" cx="0.5" cy="0.72" r="0.62">
          <stop offset="0" stopColor="#6d5f86" />
          <stop offset="0.6" stopColor="#3d3054" />
          <stop offset="1" stopColor="#1e1433" />
        </radialGradient>
        <g id="binder-hole">
          <ellipse cy="1" rx="6.4" ry="5.6" fill="#fff" />
          <ellipse cy="0.2" rx="6.1" ry="5.3" fill="url(#binder-depth)" />
        </g>
        <linearGradient id="binder-sink-shade" x1="0" x2="0" y1="0" y2="1">
          <stop offset="0.45" stopColor="#1e1433" stopOpacity="0" />
          <stop offset="1" stopColor="#1e1433" stopOpacity="0.85" />
        </linearGradient>
        <path id="binder-sink" d="M-3.3 -1 L3.3 -1 L3.3 3 Q0 4.6 -3.3 3Z" fill="url(#binder-sink-shade)" />
        <linearGradient id="binder-edge" {...along}>
          <stop offset="0" stopColor="#4a4257" />
          <stop offset="0.5" stopColor="#6f687c" />
          <stop offset="1" stopColor="#3a3246" />
        </linearGradient>
        <linearGradient id="binder-steel" {...along}>
          <stop offset="0" stopColor="#8d8699" />
          <stop offset="0.13" stopColor="#d9d6df" />
          <stop offset="0.3" stopColor="#b3adbd" />
          <stop offset="0.46" stopColor="#e9e7ed" />
          <stop offset="0.58" stopColor="#a8a2b4" />
          <stop offset="0.78" stopColor="#cfcbd7" />
          <stop offset="0.9" stopColor="#857d92" />
          <stop offset="1" stopColor="#5d5569" />
        </linearGradient>
        <linearGradient id="binder-shine" {...along}>
          <stop offset="0" stopColor="#fff" stopOpacity="0.1" />
          <stop offset="0.16" stopColor="#fff" stopOpacity="0.95" />
          <stop offset="0.32" stopColor="#fff" stopOpacity="0.35" />
          <stop offset="0.46" stopColor="#fff" />
          <stop offset="0.62" stopColor="#fff" stopOpacity="0.25" />
          <stop offset="0.8" stopColor="#fff" stopOpacity="0.7" />
          <stop offset="1" stopColor="#fff" stopOpacity="0" />
        </linearGradient>
        <filter id="binder-blur" x="-20%" y="-60%" width="140%" height="240%">
          <feGaussianBlur stdDeviation="1.7" />
        </filter>
      </defs>
    </svg>
  );
}
