import { execFileSync } from 'node:child_process';
import path from 'node:path';

const repository = path.resolve(__dirname, '../..');

export const HTTP_PORT = '8088';

/** A compose project of its own: the owner's local stack and its volumes are never touched. */
export function compose(...args: string[]): void {
  execFileSync(
    'docker',
    [
      'compose',
      '-p',
      'pitscc-e2e',
      '-f',
      'infrastructure/docker-compose.yml',
      '-f',
      'tests/e2e/docker-compose.e2e.yml',
      ...args,
    ],
    { cwd: repository, stdio: 'inherit' },
  );
}
