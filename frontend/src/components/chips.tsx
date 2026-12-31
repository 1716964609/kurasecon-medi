import { cn } from "@/lib/utils";

/** 横に並べて、一つを選ぶ。絞り込みと、小さな切り替えに使う */
export function Chips<Value extends string>({
  label,
  options,
  value,
  onChange,
}: {
  label: string;
  options: readonly Value[];
  value: Value;
  onChange: (value: Value) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-1.5">
      {options.map((option) => (
        <button
          key={option}
          type="button"
          aria-pressed={option === value}
          className={cn(
            "h-8 rounded-full bg-muted px-4 outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
            option === value && "bg-accent font-bold text-accent-foreground hover:bg-accent",
          )}
          onClick={() => onChange(option)}
        >
          {option}
        </button>
      ))}
    </div>
  );
}
