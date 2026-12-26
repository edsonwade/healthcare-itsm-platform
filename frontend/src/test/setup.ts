import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { server } from './msw/server';

// The first test of a file that opens a lazy route also waits for its modules to be transformed
// and loaded; on a busy machine (or CI) that takes longer than the default second.
configure({ asyncUtilTimeout: 4_000 });

// jsdom has HTMLDialogElement but not its modal methods. Only opening and closing are imitated;
// the focus trap and Escape are the browser's (tests dispatch `cancel` themselves). Some test
// files run in the node environment, where the class does not exist.
if (typeof HTMLDialogElement !== 'undefined') {
  HTMLDialogElement.prototype.showModal ??= function showModal(this: HTMLDialogElement) {
    this.open = true;
  };
  HTMLDialogElement.prototype.close ??= function close(this: HTMLDialogElement) {
    this.open = false;
  };
}

// jsdom has no canvas: axe asks for one and jsdom prints "Not implemented" before giving nothing.
// Giving nothing directly keeps the same result without the noise.
if (typeof HTMLCanvasElement !== 'undefined') {
  HTMLCanvasElement.prototype.getContext = () => null;
}

// Network is mocked for every jsdom test: an unmocked request is a test failure.
beforeAll(() => {
  server.listen({ onUnhandledRequest: 'error' });
});

afterEach(() => {
  cleanup();
  server.resetHandlers();
});

afterAll(() => {
  server.close();
});
