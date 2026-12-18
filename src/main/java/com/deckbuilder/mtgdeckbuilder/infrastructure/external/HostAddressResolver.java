package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/**
 * DNS seam for external import host validation. Production uses the JVM
 * resolver; tests inject deterministic addresses without touching the network.
 */
public interface HostAddressResolver {

	List<InetAddress> resolve(String host) throws UnknownHostException;
}
