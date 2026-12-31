const POS: Record<string, [number, number]> = {
  gateway: [14, 24],
  order: [48, 14],
  payment: [80, 26],
  inventory: [26, 74],
  db: [66, 78],
}

const EDGES: [string, string][] = [
  ['gateway', 'order'],
  ['gateway', 'payment'],
  ['gateway', 'inventory'],
  ['order', 'db'],
  ['payment', 'db'],
  ['inventory', 'db'],
]

export default function ServiceGrid({
  affected,
  selected,
  rootCause,
}: {
  affected: string[]
  selected: string | null
  rootCause: string | null
}) {
  const affectedSet = new Set(affected)
  return (
    <div className="absolute inset-0" data-testid="service-grid">
      <svg
        className="absolute inset-0 w-full h-full"
        viewBox="0 0 100 100"
        preserveAspectRatio="none"
        aria-hidden="true"
      >
        {EDGES.map(([a, b]) => {
          const hot = affectedSet.has(a) || affectedSet.has(b)
          return (
            <line
              key={`${a}-${b}`}
              x1={POS[a][0]}
              y1={POS[a][1]}
              x2={POS[b][0]}
              y2={POS[b][1]}
              stroke={hot ? '#FF3333' : '#2E2E38'}
              strokeOpacity={hot ? 0.55 : 1}
              strokeWidth={1.5}
              vectorEffect="non-scaling-stroke"
            />
          )
        })}
      </svg>
      {Object.entries(POS).map(([name, [x, y]]) => {
        const isAffected = affectedSet.has(name)
        const isRoot = rootCause === name
        const isSelected = selected === name
        return (
          <div
            key={name}
            data-service={name}
            data-affected={isAffected ? '1' : undefined}
            data-root={isRoot ? '1' : undefined}
            data-selected={isSelected ? '1' : undefined}
            style={{ left: `${x}%`, top: `${y}%` }}
            className={`absolute -translate-x-1/2 -translate-y-1/2 px-3 py-2 border-2 bg-panel font-mono text-[11px] whitespace-nowrap select-none transition-colors ${
              isAffected
                ? 'border-alarm text-alarm animate-pulse'
                : isSelected
                  ? 'border-blue-400 text-blue-300'
                  : 'border-line text-fg'
            }`}
          >
            {name}
            {isRoot && (
              <span className="ml-1 border border-blue-400 px-1 text-[9px] text-blue-300">ROOT</span>
            )}
          </div>
        )
      })}
    </div>
  )
}
