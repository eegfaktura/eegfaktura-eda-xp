### Fixed
- **Outbound requests are processed again after a mosquitto restart** (platform#171): when the broker came back without the
  persisted session, the `eda/request` listener reconnected but did not subscribe again. It received nothing until the pod
  was restarted, without any error, and the requests were lost. A lost connection now restarts the listener, which
  subscribes again; it pauses at most about 6 s between two tries (the time for noticing a dead link, a connect timeout or
  a cached DNS failure comes on top). From this version on the xp-adapter does not have to be restarted after a mosquitto
  restart. Requests published while the broker is down, or before the new subscription on a broker that lost the session,
  are still lost. Topics, payloads, QoS and client ids are unchanged.
- **A request is acknowledged when the listener takes it up**, not when it arrives in its buffer: after a lost connection or
  a pod restart the broker delivers the waiting ones again, as long as it kept the session.
- While the broker is unreachable, the listener logs one warning per try instead of two.
