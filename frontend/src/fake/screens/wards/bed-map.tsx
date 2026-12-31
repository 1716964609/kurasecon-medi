import { useFakeStore } from "@/fake/store";
import { cn } from "@/lib/utils";
import { formatShortDate } from "@/lib/format";
import { RoomHeading } from "./room-list";
import { dischargeLabel, type RoomView } from "./rooms";

/** 病床マップ。空いている病床を押すと、入院の登録が開く */
export function BedMap({
  views,
  date,
  showsWard,
  selectedId,
  onSelect,
  onAdmit,
}: {
  views: RoomView[];
  date: string;
  showsWard: boolean;
  selectedId?: string;
  onSelect: (id: string) => void;
  onAdmit: (bed: string) => void;
}) {
  const { data } = useFakeStore();

  return (
    <div className="grid grid-cols-2 gap-4">
      {views.map((view) => (
        <section key={view.room.id} aria-label={`${view.room.name}号室`} className="rounded-lg bg-muted px-4 py-3">
          <h3 className="mb-2.5">
            <RoomHeading view={view} showsWard={showsWard} />
          </h3>
          <ul className="grid grid-cols-2 gap-2">
            {view.beds.map(({ bed, label, stay }) => {
              const patient = data.patients.find((p) => p.id === stay?.patientId);
              const planned = data.hospitalizations.find(
                (h) => h.status === "入院予定" && h.roomId === view.room.id && h.bed === bed,
              );
              const plannedPatient = data.patients.find((p) => p.id === planned?.patientId);
              const isSelected = stay !== undefined && stay.id === selectedId;
              return (
                <li key={bed}>
                  <button
                    type="button"
                    aria-pressed={isSelected}
                    className={cn(
                      "flex h-19 w-full flex-col justify-center rounded-lg px-3.5 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring",
                      patient
                        ? "bg-background hover:bg-secondary"
                        : "border border-dashed border-input hover:bg-background",
                      isSelected && "bg-row-selected",
                    )}
                    onClick={() => (stay ? onSelect(stay.id) : onAdmit(label))}
                  >
                    <span className="text-xs text-muted-foreground">{bed}</span>
                    {stay && patient ? (
                      <>
                        <span className="font-bold">{patient.name}</span>
                        <span className="text-xs text-muted-foreground">
                          {stay.department}
                          {stay.dischargedOn && `　退院 ${dischargeLabel(stay, date)}`}
                        </span>
                      </>
                    ) : (
                      <span className="text-muted-foreground">
                        {plannedPatient
                          ? `${plannedPatient.name}（${formatShortDate(planned!.admittedOn!)} 予定）`
                          : "空き"}
                      </span>
                    )}
                  </button>
                </li>
              );
            })}
          </ul>
        </section>
      ))}
    </div>
  );
}
