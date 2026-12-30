import { randomBytes } from "node:crypto";
import { startProxy } from "./proxy";
import { compose, removeStack } from "./stack";

/** Builds and starts a stack of its own with random passwords. Returns the function that removes it with its data. */
export default async function setup(): Promise<() => Promise<void>> {
  process.env.SAMMICH_DB_PASSWORD = randomBytes(32).toString("hex");
  process.env.SAMMICH_OWNER_PASSWORD = randomBytes(32).toString("hex");
  // What an aborted run left. Its passwords are lost.
  removeStack();
  try {
    compose("up", "--build", "--detach", "--wait");
    const stopProxy = await startProxy();
    return async () => {
      await stopProxy();
      removeStack();
    };
  } catch (error) {
    removeStack();
    throw error;
  }
}
