import type { Language } from '../institutional/content';
import type { RegistryRecord } from './demoRegistry';
import { v8Copy } from './enterpriseV8Copy';
import assets from './fictional-fleet.webp';

const names = ['Miguel Ortega', 'Carlos Ruiz', 'Laura Martín', 'Diego Navarro'];
const models = ['Volvo FH', 'Scania R 450', 'MAN TGX', 'Mercedes-Benz Actros'];
function assignedIndex(record: RegistryRecord | undefined, kind: 'driver' | 'truck') {
  if (!record) return 0;
  const found = (kind === 'driver' ? names : models).indexOf(record.name);
  if (found >= 0) return found;
  // Other registrations receive one of the clearly marked illustrative portraits.
  return (
    Array.from(record.id).reduce((hash, char) => (hash * 31 + char.charCodeAt(0)) >>> 0, 0) % 4
  );
}
export function EnterpriseMedia({
  record,
  kind,
  language,
  large = false,
}: {
  record: RegistryRecord | undefined;
  kind: 'driver' | 'truck';
  language: Language;
  large?: boolean;
}) {
  if (!record)
    return (
      <span className="wj-v8-media wj-v8-media-empty" aria-hidden="true">
        —
      </span>
    );
  const index = assignedIndex(record, kind);
  const label = v8Copy[language][kind === 'driver' ? 'photo' : 'truckPhoto'] + ' · ' + record.name;
  return (
    <span
      role="img"
      aria-label={label}
      title={label}
      className="wj-v8-media"
      data-kind={kind}
      data-large={large}
      style={{
        backgroundImage: `url("${assets}")`,
        backgroundPosition: `${(index * 100) / 3}% ${kind === 'driver' ? 0 : 100}%`,
      }}
    />
  );
}
