import { Popover } from "@base-ui/react/popover";
import { useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { StaffList } from "./staff-list";

/** 職種ごとの、主に使うところ */
const MAIN_WORK: Record<string, string> = {
  医師: "診察、オーダー、傷病名",
  看護師: "病棟、バイタル、注射の実施",
  薬剤師: "処方の受諾、注射ラベル",
  臨床検査技師: "検体検査の結果",
  診療放射線技師: "照射の受付と実施",
  理学療法士: "リハビリの実施",
  管理栄養士: "食事のオーダー",
  医療事務: "受付、会計、レセプト",
  システム管理者: "設定、マスター",
};

/** これより狭い画面（スマートフォン）では、白い枠の横に一覧が入らない（px） */
const NARROW = 900;

/** 入力しないで試すボタン。押すと、白い枠の右に職種の一覧を開く。狭い画面では、ボタンの上に重ねて開く */
export function DemoLogin({
  occupations,
  disabled,
  onSelect,
}: {
  occupations: string[];
  disabled: boolean;
  onSelect: (occupation: string) => void;
}) {
  const trigger = useRef<HTMLButtonElement>(null);
  const [isNarrow, setIsNarrow] = useState(false);
  return (
    <Popover.Root onOpenChange={(isOpen) => isOpen && setIsNarrow(window.innerWidth < NARROW)}>
      <div className="relative isolate">
        <span aria-hidden className="absolute inset-0 -z-10 animate-breathe rounded-full bg-glow blur-lg" />
        <Popover.Trigger
          ref={trigger}
          render={<Button size="lg" className="w-full bg-primary-light hover:bg-primary" />}
        >
          パスワードなしで試す
        </Popover.Trigger>
      </div>
      <Popover.Portal>
        <Popover.Positioner
          anchor={() => (isNarrow ? trigger.current : (trigger.current?.closest("form") ?? null))}
          side={isNarrow ? "top" : "right"}
          sideOffset={isNarrow ? 8 : 24}
          collisionPadding={16}
        >
          <Popover.Popup className="max-h-(--available-height) max-w-(--available-width) overflow-y-auto overscroll-contain rounded-xl bg-popover p-6 shadow-2xl outline-none duration-150 data-closed:animate-out data-closed:fade-out-0 data-open:animate-in data-open:fade-in-0 data-open:slide-in-from-left-4 motion-reduce:animate-none">
            <StaffList
              title="だれとして試しますか"
              description={`${occupations.length} つの職種から選べます。患者も医療機関も架空です。実在の人の情報は、入れないでください。`}
              disabled={disabled}
              choices={occupations.map((occupation) => ({
                key: occupation,
                name: occupation,
                note: MAIN_WORK[occupation] ?? "",
                onSelect: () => onSelect(occupation),
              }))}
            />
          </Popover.Popup>
        </Popover.Positioner>
      </Popover.Portal>
    </Popover.Root>
  );
}
