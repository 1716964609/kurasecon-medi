import { SearchIcon } from "lucide-react";
import { Input } from "@/components/ui/input";

/** 左の紙の一番上に置く、いまの一覧から患者を探す欄。すべての患者から探すのは、主メニューの虫めがね */
export function PatientSearchBox({
  value,
  placeholder = "この一覧から探す",
  onChange,
}: {
  value: string;
  placeholder?: string;
  onChange: (value: string) => void;
}) {
  return (
    <div className="relative">
      <SearchIcon
        className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden
      />
      <Input
        type="search"
        aria-label="この一覧から患者を探す"
        placeholder={placeholder}
        className="bg-background pl-9 shadow-raised"
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
    </div>
  );
}
