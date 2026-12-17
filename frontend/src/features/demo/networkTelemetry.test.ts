import { describe, expect, it } from 'vitest';
import { appendNetworkSample, networkSeries } from './networkTelemetry';

describe('observed network telemetry', () => {
  it('derives distance added from actual observations, not total distance', () => {
    const series = networkSeries([
      { at: 1000, km: 500 },
      { at: 3000, km: 515 },
      { at: 5000, km: 520 },
    ]);
    expect(series).toEqual({
      elapsed: 4,
      gain: 20,
      points: [
        { seconds: 0, km: 0 },
        { seconds: 2, km: 15 },
        { seconds: 4, km: 20 },
      ],
    });
  });
  it('keeps a rolling 60-second window', () => {
    expect(
      appendNetworkSample(
        [
          { at: 1000, km: 200 },
          { at: 6000, km: 220 },
        ],
        { at: 64000, km: 230 },
      ),
    ).toEqual([
      { at: 6000, km: 220 },
      { at: 64000, km: 230 },
    ]);
  });
  it('starts a new window after a restart and stays flat during a pause', () => {
    const reset = appendNetworkSample([{ at: 1000, km: 200 }], { at: 3000, km: 100 });
    expect(reset).toEqual([{ at: 3000, km: 100 }]);
    expect(networkSeries(appendNetworkSample(reset, { at: 5000, km: 100 })).gain).toBe(0);
  });
  it('ignores non-increasing timestamps', () => {
    const current = [{ at: 1000, km: 200 }];
    expect(appendNetworkSample(current, { at: 1000, km: 220 })).toEqual(current);
  });
});
