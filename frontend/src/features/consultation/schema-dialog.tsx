"use client";

import { useRef, useState } from "react";
import { Chips } from "@/components/chips";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { SIZE, TEMPLATES, templateUrl } from "./schema-templates";

const COLORS = [
  { name: "赤", value: "#c8323c" },
  { name: "青", value: "#2458c4" },
  { name: "黒", value: "#26222e" },
];
const WIDTHS = { 細い: 3, ふつう: 6, 太い: 14 } as const;
const WIDTH_NAMES = Object.keys(WIDTHS) as (keyof typeof WIDTHS)[];

type Line = { color: string; width: number; points: [number, number][] };

/** シェーマを描く（UC-027 の手順 3） */
export function SchemaDialog({
  open,
  onClose,
  onSave,
}: {
  open: boolean;
  onClose: () => void;
  /** 待つものを返すと、終わるまで二重に押せない */
  onSave: (image: { title: string; url: string }) => unknown;
}) {
  return (
    <Dialog open={open} onOpenChange={(next) => !next && onClose()}>
      <DialogContent className="sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>シェーマを描く</DialogTitle>
          <DialogDescription>下絵を選び、その上に描きます。保存すると、診療録に入ります。</DialogDescription>
        </DialogHeader>
        <Drawing onSave={onSave} />
      </DialogContent>
    </Dialog>
  );
}

function Drawing({ onSave }: { onSave: (image: { title: string; url: string }) => unknown }) {
  const { isSending, reasons, submit } = useSubmit();
  const [templateName, setTemplateName] = useState(TEMPLATES[1].name);
  const [title, setTitle] = useState("");
  const [color, setColor] = useState(COLORS[0]);
  const [width, setWidth] = useState<keyof typeof WIDTHS>("ふつう");
  const [lines, setLines] = useState<Line[]>([]);
  const isDrawing = useRef(false);
  const background = templateUrl(TEMPLATES.find((t) => t.name === templateName)!);

  function pointOf(event: React.PointerEvent<SVGSVGElement>): [number, number] {
    const box = event.currentTarget.getBoundingClientRect();
    return [
      Math.round(((event.clientX - box.left) / box.width) * SIZE),
      Math.round(((event.clientY - box.top) / box.height) * SIZE),
    ];
  }

  async function save() {
    await onSave({ title: title.trim() || templateName, url: await toPng(background, lines) });
  }

  return (
    <>
      <Chips
        label="下絵"
        options={TEMPLATES.map((t) => t.name)}
        value={templateName}
        onChange={(name) => {
          setTemplateName(name);
          setLines([]);
        }}
      />
      <div className="grid grid-cols-[1fr_11rem] gap-5">
        <svg
          viewBox={`0 0 ${SIZE} ${SIZE}`}
          role="img"
          aria-label={`${templateName}に描いた図`}
          className="mx-auto w-full max-w-120 cursor-crosshair touch-none rounded-lg ring-1 ring-border"
          onPointerDown={(event) => {
            event.currentTarget.setPointerCapture(event.pointerId);
            isDrawing.current = true;
            setLines([...lines, { color: color.value, width: WIDTHS[width], points: [pointOf(event)] }]);
          }}
          onPointerMove={(event) => {
            if (!isDrawing.current) return;
            const point = pointOf(event);
            setLines((all) => [...all.slice(0, -1), { ...all.at(-1)!, points: [...all.at(-1)!.points, point] }]);
          }}
          onPointerUp={() => (isDrawing.current = false)}
        >
          <image href={background} width={SIZE} height={SIZE} />
          {lines.map((line, index) => (
            <polyline
              key={index}
              points={pointsOf(line)}
              fill="none"
              stroke={line.color}
              strokeWidth={line.width}
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          ))}
        </svg>
        <div className="flex flex-col gap-4">
          <div role="group" aria-label="色" className="flex gap-2">
            {COLORS.map((c) => (
              <button
                key={c.name}
                type="button"
                aria-label={c.name}
                aria-pressed={c === color}
                className={cn(
                  "size-9 rounded-full outline-none focus-visible:ring-2 focus-visible:ring-ring",
                  c === color && "ring-2 ring-primary ring-offset-2",
                )}
                style={{ background: c.value }}
                onClick={() => setColor(c)}
              />
            ))}
          </div>
          <Chips label="線の太さ" options={WIDTH_NAMES} value={width} onChange={setWidth} />
          <Button variant="secondary" disabled={lines.length === 0} onClick={() => setLines(lines.slice(0, -1))}>
            一つ戻す
          </Button>
          <Button variant="ghost" disabled={lines.length === 0} onClick={() => setLines([])}>
            全部消す
          </Button>
          <label className="mt-auto flex flex-col gap-1.5 font-medium">
            題
            <Input
              value={title}
              placeholder={templateName}
              maxLength={50}
              onChange={(event) => setTitle(event.target.value)}
            />
          </label>
        </div>
      </div>
      <Refusal reasons={reasons} />
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button disabled={isSending || lines.length === 0} onClick={() => submit(save)}>
          診療録に入れる
        </Button>
      </DialogFooter>
    </>
  );
}

/** 点を打っただけでも見えるように、始めの点を重ねる */
const pointsOf = ({ points }: Line) => [points[0], ...points].map((p) => p.join(",")).join(" ");

/** 下絵と線を 1 枚の画像にする */
async function toPng(background: string, lines: Line[]) {
  const image = new Image();
  image.src = background;
  await image.decode();
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = SIZE;
  const context = canvas.getContext("2d")!;
  context.drawImage(image, 0, 0, SIZE, SIZE);
  context.lineCap = context.lineJoin = "round";
  for (const { color, width, points } of lines) {
    context.strokeStyle = color;
    context.lineWidth = width;
    context.beginPath();
    context.moveTo(...points[0]);
    for (const point of points) context.lineTo(...point);
    context.stroke();
  }
  return canvas.toDataURL("image/png");
}
