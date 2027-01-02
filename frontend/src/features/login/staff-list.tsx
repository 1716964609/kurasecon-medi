type StaffChoice = { key: string; name: string; note: string; onSelect: () => void };

/** ログインの画面の右に置く、選べる職員の一覧 */
export function StaffList({
  title,
  description,
  choices,
  disabled,
}: {
  title: string;
  description: string;
  choices: StaffChoice[];
  disabled?: boolean;
}) {
  return (
    <section aria-label={title} className="w-80 max-w-full">
      <h2 className="font-heading text-lg font-semibold">{title}</h2>
      <p className="mt-1 mb-3 text-muted-foreground">{description}</p>
      <ul className="divide-y overflow-hidden rounded-lg bg-background">
        {choices.map((choice) => (
          <li key={choice.key}>
            <button
              type="button"
              disabled={disabled}
              className="flex w-full items-baseline justify-between gap-4 px-4 py-2.5 text-left outline-none hover:bg-secondary focus-visible:bg-secondary disabled:opacity-60"
              onClick={choice.onSelect}
            >
              <span className="font-medium whitespace-nowrap">{choice.name}</span>
              <span className="text-right text-xs text-muted-foreground">{choice.note}</span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
