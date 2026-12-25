import { generateKeyPairSync, randomBytes } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { compose, HTTP_PORT } from './stack';

const random = () => randomBytes(24).toString('base64url');

/** Builds and starts a fresh stack. The values set here reach the tests through process.env. */
export default function globalSetup(): void {
  const runtime = path.resolve(__dirname, '../.runtime');
  mkdirSync(runtime, { recursive: true });
  const { privateKey } = generateKeyPairSync('ec', {
    namedCurve: 'P-256',
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
    publicKeyEncoding: { type: 'spki', format: 'pem' },
  });
  writeFileSync(path.join(runtime, 'jwt.pem'), privateKey);

  Object.assign(process.env, {
    APP_HTTP_PORT: HTTP_PORT,
    POSTGRES_DB: 'pitscc_e2e',
    POSTGRES_USER: 'pitscc_e2e',
    POSTGRES_PASSWORD: random(),
    E2E_OWNER_USERNAME: 'e2e-owner',
    E2E_OWNER_PASSWORD: random(),
    E2E_OWNER_NEW_PASSWORD: random(),
  });

  compose('up', '-d', '--build', '--force-recreate', '--wait', '--wait-timeout', '300');
}
