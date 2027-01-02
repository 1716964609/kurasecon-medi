"use client";

import { NotebookPenIcon } from "lucide-react";
import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { formatYen } from "@/lib/money";
import { useAction } from "@/lib/query";
import { cn } from "@/lib/utils";
import type { RoomStatus } from "./bed";

const UPDATE_MEMO = graphql(`
  mutation UpdateRoomMemo($roomId: Long!, $memo: String) {
    updateRoomMemo(roomId: $roomId, memo: $memo) {
      id
    }
  }
`);

/** 病室の名前、使っている病床、男女、差額、備考（UC-077 の手順 4、A3） */
export function RoomHeading({
  status: { room, occupiedBeds, sex },
  wardName,
  isCompact,
}: {
  status: RoomStatus;
  /** すべての病棟を見ているときに添える */
  wardName?: string;
  /** 図の中に出すとき。言葉の代わりに絵にする */
  isCompact?: boolean;
}) {
  const act = useAction();
  const [isEditing, setIsEditing] = useState(false);
  const isFull = occupiedBeds >= room.bedCount;

  return (
    <span className="flex flex-wrap items-center gap-x-2.5 gap-y-1 whitespace-nowrap">
      <span className="text-[0.9375rem] font-bold">{[wardName, room.name].filter(Boolean).join(" ")}</span>
      <span className={cn("text-xs", isFull ? "font-bold" : "font-normal text-muted-foreground")}>
        {occupiedBeds}/{room.bedCount}床
      </span>
      {sex && sex !== "不明" && <Badge variant={sex === "混" ? "pending" : "secondary"}>{sex}</Badge>}
      {Number(room.roomCharge) > 0 && (
        <span className="text-xs font-normal text-muted-foreground">差額 {formatYen(Number(room.roomCharge))}</span>
      )}
      {room.memo && <span className="rounded-md bg-paper px-2 py-0.5 text-xs font-normal">{room.memo}</span>}
      <Button
        variant="ghost"
        size="xs"
        className="text-info hover:text-info"
        aria-label={`${room.name}の備考を${room.memo ? "直す" : "書く"}`}
        onClick={() => setIsEditing(true)}
      >
        {isCompact ? <NotebookPenIcon aria-hidden /> : room.memo ? "直す" : "備考"}
      </Button>
      {isEditing && (
        <FormDialog
          open
          onOpenChange={setIsEditing}
          title={`${room.name}の備考`}
          fields={[{ name: "memo", label: "備考", maxLength: 200 }]}
          initial={{ memo: room.memo ?? "" }}
          onSave={async ({ memo }) => {
            await act(UPDATE_MEMO, { roomId: room.id, memo: memo || null });
            setIsEditing(false);
          }}
        />
      )}
    </span>
  );
}
