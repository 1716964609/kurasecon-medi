"use client";

import Image from "next/image";
import { useState } from "react";
import { ImageViewer, type ViewerImage } from "@/components/image-viewer";
import { Button } from "@/components/ui/button";

/** 診療録に入れた画像 */
export type ChartImage = ViewerImage;

/** 診療録に入れた写真とシェーマ。押すと大きく見られる */
export function ChartImages({ images, onRemove }: { images: ChartImage[]; onRemove?: (id: string) => void }) {
  const [openedId, setOpenedId] = useState<string | null>(null);
  if (images.length === 0) return null;
  return (
    <>
      <ul className="flex flex-wrap gap-3">
        {images.map((image) => (
          <li key={image.id} className="w-52 overflow-hidden rounded-lg bg-muted">
            <button
              type="button"
              aria-label={`${image.title}を見る`}
              className="relative block h-44 w-full cursor-zoom-in bg-white outline-none focus-visible:ring-2 focus-visible:ring-ring"
              onClick={() => setOpenedId(image.id)}
            >
              <Image src={image.url} alt="" fill unoptimized className="object-contain" />
            </button>
            <p className="flex min-h-9 items-center gap-1 py-1.5 pr-1.5 pl-3">
              <span className="line-clamp-2 font-medium">{image.title}</span>
              {onRemove && (
                <Button
                  variant="ghost"
                  size="xs"
                  className="ml-auto text-muted-foreground"
                  aria-label={`${image.title}を外す`}
                  onClick={() => onRemove(image.id)}
                >
                  外す
                </Button>
              )}
            </p>
          </li>
        ))}
      </ul>
      {openedId && <ImageViewer images={images} startId={openedId} onClose={() => setOpenedId(null)} />}
    </>
  );
}
