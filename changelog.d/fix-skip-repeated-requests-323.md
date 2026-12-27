### Fixed
- **A request the broker delivers twice is sent to the grid operator only once** (platform#323, contract with
  eegfaktura-backend): after a lost connection the broker delivers requests again whose acknowledgement did not arrive;
  they went out a second time with a new message and conversation id. The listener now remembers the `requestId` of the
  last 1000 requests and skips a repeated one with a warning in the log. The ids are kept in memory: a request delivered
  again after a restart of eda-xp is still sent twice. Requests without an id (a backend without this change) are
  processed as before, so the order of the rollout does not matter.
