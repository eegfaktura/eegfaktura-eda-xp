### Fixed
- **Outbound requests are processed again after a mosquitto restart** (platform#171): when the broker came back without the
  persisted session, the `eda/request` listener reconnected but did not subscribe again. It received nothing until the pod
  was restarted, without any error, and the requests were lost. A lost connection now restarts the listener, which tries
  again after at most about 6 s and subscribes again; where the broker's host name does not resolve while it is down, the
  JVM's DNS cache can add 10 s. The xp-adapter no longer has to be restarted after a mosquitto restart. Requests published while the broker is down, or before the new subscription on a broker that lost the
  session, are still lost. Topics, payloads, QoS and client ids are unchanged.
- A request is now acknowledged when the listener takes it up, not when it arrives in its buffer (up to 10): after a lost
  connection the broker delivers the waiting ones again, as long as it kept the session.
