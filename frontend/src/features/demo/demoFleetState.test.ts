import { beforeEach, describe, expect, it } from 'vitest';
import {
  clearDemoFleetState,
  readDemoFleetDispatches,
  rememberDemoFleetDispatch,
  readDemoFleetProgress,
  saveDemoFleetProgress,
  readDemoFleetSpeed,
  saveDemoFleetSpeed,
  simulatedDeliveryStatus,
} from './demoFleetState';

describe('isolated fleet simulation', () => {
  beforeEach(() => clearDemoFleetState());

  it('dispatches planned journeys before allowing completion', () => {
    expect(simulatedDeliveryStatus('PLANNED', false, true)).toBe('PLANNED');
    expect(simulatedDeliveryStatus('PLANNED', true, false)).toBe('IN_TRANSIT');
    expect(simulatedDeliveryStatus('PLANNED', true, true)).toBe('DELIVERED');
    expect(simulatedDeliveryStatus('IN_TRANSIT', false, true)).toBe('DELIVERED');
    expect(simulatedDeliveryStatus('DELIVERED', false, false)).toBe('DELIVERED');
  });

  it('persists progress and dispatch without sharing state with another workspace', () => {
    rememberDemoFleetDispatch('a', 'truck');
    rememberDemoFleetDispatch('a', 'truck');
    saveDemoFleetProgress('a', new Map([['truck', 0.45]]));
    saveDemoFleetSpeed('a', 2);
    expect([...readDemoFleetDispatches('a')]).toEqual(['truck']);
    expect(readDemoFleetProgress('a').get('truck')).toBe(0.45);
    expect(readDemoFleetSpeed('a')).toBe(2);
    expect(readDemoFleetDispatches('b').size).toBe(0);
    expect(readDemoFleetProgress('b').size).toBe(0);
    expect(readDemoFleetSpeed('b')).toBe(1);
  });

  it('resets the selected workspace without removing another workspace', () => {
    rememberDemoFleetDispatch('a', 'truck-a');
    rememberDemoFleetDispatch('b', 'truck-b');
    clearDemoFleetState('a');
    expect(readDemoFleetDispatches('a').size).toBe(0);
    expect(readDemoFleetDispatches('b').has('truck-b')).toBe(true);
    clearDemoFleetState();
    expect(readDemoFleetDispatches('b').size).toBe(0);
  });
});
