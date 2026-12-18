package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

@Component
public class SystemHostAddressResolver implements HostAddressResolver {

	@Override
	public List<InetAddress> resolve(String host) throws UnknownHostException {
		return Arrays.asList(InetAddress.getAllByName(host));
	}
}
