import type { ReactNode } from 'react';
import { StatusBadge } from '../../shared/components/StatusBadge';

interface Props {
  status: string;
  children: ReactNode;
}

function toneForStatus(status: string) {
  switch (status) {
    case 'AVAILABLE':
    case 'ACTIVE':
    case 'READY':
    case 'COMPLETED':
    case 'DELIVERED':
      return 'success';

    case 'PLANNED':
    case 'PENDING':
    case 'IN_MAINTENANCE':
      return 'warning';

    case 'IN_TRANSIT':
      return 'info';

    case 'OUT_OF_SERVICE':
    case 'EXPIRED':
      return 'critical';

    default:
      return 'neutral';
  }
}

export function OperationalStatus({ status, children }: Props) {
  return <StatusBadge tone={toneForStatus(status)}>{children}</StatusBadge>;
}
