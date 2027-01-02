"use client";

import { ChevronLeftIcon, ChevronRightIcon } from "lucide-react";
import Image from "next/image";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { cn } from "@/lib/utils";

export type ViewerImage = { id: string; title: string; url: string; note?: string };

const LAYOUTS = ["1 枚", "2 枚を並べる"] as const;

/** 写真、シェーマ、エックス線などを大きく見る。2 枚を並べて、前と後を見くらべられる */
export function ImageViewer({
  images,
  startId,
  onClose,
  actions,
}: {
  images: ViewerImage[];
  startId: string;
  onClose: () => void;
  /** 選んだ画像への操作 */
  actions?: (id: string) => React.ReactNode;
}) {
  const [layout, setLayout] = useState<(typeof LAYOUTS)[number]>("1 枚");
  const [index, setIndex] = useState(() =>
    Math.max(
      0,
      images.findIndex(({ id }) => id === startId),
    ),
  );
  const isPair = layout === "2 枚を並べる";
  const last = images.length - (isPair ? 2 : 1);
  const first = Math.min(index, last);
  const shown = images.slice(first, first + (isPair ? 2 : 1));
  const move = (step: number) => setIndex(Math.max(0, Math.min(last, first + step)));

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent
        className="sm:max-w-[min(76rem,calc(100%-3rem))]"
        onKeyDown={(event) => {
          if (event.key === "ArrowLeft") move(-1);
          if (event.key === "ArrowRight") move(1);
        }}
      >
        <DialogHeader>
          <DialogTitle>{shown.map(({ title }) => title).join("　と　")}</DialogTitle>
          <DialogDescription>画像を押すと、そこを大きくします。もう一度押すと戻ります。</DialogDescription>
        </DialogHeader>
        <div className={cn("grid gap-3", isPair && "grid-cols-2")}>
          {shown.map((image) => (
            <Pane key={image.id} image={image} />
          ))}
        </div>
        {images.length > 1 && (
          <div className="flex items-center gap-2">
            <Chips label="並べ方" options={LAYOUTS} value={layout} onChange={setLayout} />
            <Button variant="secondary" className="ml-auto" disabled={first === 0} onClick={() => move(-1)}>
              <ChevronLeftIcon data-icon="inline-start" aria-hidden />
              前の画像
            </Button>
            <span className="min-w-14 text-center text-muted-foreground tabular-nums">
              {first + 1} / {images.length}
            </span>
            <Button variant="secondary" disabled={first >= last} onClick={() => move(1)}>
              次の画像
              <ChevronRightIcon data-icon="inline-end" aria-hidden />
            </Button>
          </div>
        )}
        {actions && !isPair && <DialogFooter>{actions(shown[0].id)}</DialogFooter>}
      </DialogContent>
    </Dialog>
  );
}

function Pane({ image: { title, url, note } }: { image: ViewerImage }) {
  const [center, setCenter] = useState<string | null>(null);
  return (
    <figure className="flex min-w-0 flex-col gap-1.5">
      <button
        type="button"
        aria-label={center ? `${title}を元の大きさに戻す` : `${title}を大きくする`}
        className={cn(
          "relative block h-[62vh] overflow-hidden rounded-lg bg-foreground outline-none focus-visible:ring-2 focus-visible:ring-ring",
          center ? "cursor-zoom-out" : "cursor-zoom-in",
        )}
        onClick={(event) => {
          const box = event.currentTarget.getBoundingClientRect();
          const x = ((event.clientX - box.left) / box.width) * 100;
          const y = ((event.clientY - box.top) / box.height) * 100;
          setCenter(center ? null : `${x}% ${y}%`);
        }}
      >
        <Image
          src={url}
          alt={title}
          fill
          unoptimized
          className="object-contain transition-transform"
          style={center ? { transform: "scale(2.5)", transformOrigin: center } : undefined}
        />
      </button>
      <figcaption className="flex gap-3">
        <span className="font-bold">{title}</span>
        <span className="text-muted-foreground">{note}</span>
      </figcaption>
    </figure>
  );
}
