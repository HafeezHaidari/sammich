import { type RefObject, useCallback, useEffect, useRef, useState } from "react";
import { ApiError } from "./api";
import { type FieldErrors, splitErrors } from "./form";

interface State {
  busy: boolean;
  fields: FieldErrors;
  /** Errors without a field, as sentences. */
  other: string[];
  /** Everything that is not about the input, for example a lost connection. */
  error: ApiError | null;
}

const IDLE: State = { busy: false, fields: {}, other: [], error: null };

export interface Submit extends State {
  /** Runs the request unless one is already running, so a double click sends only one. Returns whether it worked. */
  run: (send: () => Promise<void>) => Promise<boolean>;
  /** Shows errors that were found without the server. */
  reject: (fields: FieldErrors) => void;
  reset: () => void;
  /** Known at once, unlike `busy`, which changes with the next render. */
  running: RefObject<boolean>;
}

/**
 * State of a form that is being sent. After an error, the first field with one gets the focus.
 *
 * @param labels names of the fields for messages, by the name the server uses. Must stay the same between renders.
 */
export function useSubmit(form: RefObject<HTMLElement | null>, labels: Record<string, string>): Submit {
  const [state, setState] = useState(IDLE);
  const running = useRef(false);

  useEffect(() => {
    if (Object.keys(state.fields).length > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus();
    }
  }, [form, state.fields]);

  const run = useCallback(
    async (send: () => Promise<void>) => {
      if (running.current) {
        return false;
      }
      running.current = true;
      setState({ ...IDLE, busy: true });
      try {
        await send();
        running.current = false;
        setState(IDLE);
        return true;
      } catch (failure) {
        running.current = false;
        const error = failure instanceof ApiError ? failure : new ApiError("server");
        const { fields, other } = splitErrors(error, labels);
        setState({ busy: false, fields, other, error: error.errors.length > 0 ? null : error });
        return false;
      }
    },
    [labels],
  );
  const reject = useCallback((fields: FieldErrors) => setState({ ...IDLE, fields }), []);
  const reset = useCallback(() => setState(IDLE), []);

  return { ...state, run, reject, reset, running };
}
