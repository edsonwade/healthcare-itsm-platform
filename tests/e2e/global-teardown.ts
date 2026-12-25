import { compose } from './stack';

/** Stops the containers and removes nothing: their logs stay available after a failed run. */
export default function globalTeardown(): void {
  compose('stop');
}
