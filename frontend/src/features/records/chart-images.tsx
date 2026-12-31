import Image from "next/image";
import { Button } from "@/components/ui/button";

/** 診療録に入れた画像 */
export type ChartImage = { id: string; title: string; url: string };

/** 診療録に入れた写真とシェーマ */
export function ChartImages({ images, onRemove }: { images: ChartImage[]; onRemove?: (id: string) => void }) {
  if (images.length === 0) return null;
  return (
    <ul className="flex flex-wrap gap-3">
      {images.map((image) => (
        <li key={image.id} className="w-44 overflow-hidden rounded-lg bg-muted">
          <a href={image.url} target="_blank" rel="noreferrer" className="relative block h-40 bg-white">
            <Image src={image.url} alt={image.title} fill unoptimized className="object-contain" />
          </a>
          <p className="flex min-h-9 items-center gap-1 py-1 pr-1.5 pl-3">
            <span className="truncate font-medium">{image.title}</span>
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
  );
}
