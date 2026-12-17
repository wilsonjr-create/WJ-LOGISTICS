export interface NetworkSample {
  at: number;
  km: number;
}

const WINDOW_MS = 60_000;

export function appendNetworkSample(
  samples: readonly NetworkSample[],
  next: NetworkSample,
): NetworkSample[] {
  const last = samples.at(-1);
  if (last && next.at <= last.at) return [...samples];
  // A simulation restart is a new observation window, not negative mileage.
  if (last && next.km < last.km) return [next];
  return [...samples.filter((sample) => sample.at >= next.at - WINDOW_MS), next];
}

export function networkSeries(samples: readonly NetworkSample[]) {
  const first = samples[0];
  const last = samples.at(-1);
  if (!first || !last) return { elapsed: 0, gain: 0, points: [] };
  const elapsed = Math.max(0, (last.at - first.at) / 1000);
  const points = samples.map((sample) => ({
    seconds: (sample.at - first.at) / 1000,
    km: Math.max(0, sample.km - first.km),
  }));
  return { elapsed, gain: Math.max(0, last.km - first.km), points };
}
