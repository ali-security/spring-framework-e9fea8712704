/*
 * Copyright 2002-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.web.servlet.resource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.test.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the deprecated {@link GzipResourceResolver}.
 */
@SuppressWarnings("deprecation")
public class GzipResourceResolverTests {

	private ResourceResolverChain resolver;

	private List<Resource> locations;


	@BeforeAll
	public static void createGzippedResources() throws IOException {
		EncodedResourceResolverTests.createGzippedFile("/js/foo.js");
	}


	@BeforeEach
	public void setup() {
		Cache cache = new ConcurrentMapCache("resourceCache");

		List<ResourceResolver> resolvers = new ArrayList<>();
		resolvers.add(new CachingResourceResolver(cache));
		resolvers.add(new GzipResourceResolver());
		resolvers.add(new PathResourceResolver());
		this.resolver = new DefaultResourceResolverChain(resolvers);

		this.locations = new ArrayList<>();
		this.locations.add(new ClassPathResource("test/", getClass()));
	}


	@Test
	public void resolveGzipped() {
		for (String acceptEncoding : new String[] {"gzip", "GZIP", "deflate, gzip;q=1.0", " br , gzip "}) {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
			request.addHeader("Accept-Encoding", acceptEncoding);
			Resource resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);

			assertThat(resolved.getDescription()).as(acceptEncoding).isEqualTo(getResource("js/foo.js.gz").getDescription());
			assertThat(resolved).as(acceptEncoding).isInstanceOf(HttpResource.class);
		}
	}

	@Test
	public void doNotResolveGzippedWhenAcceptEncodingOnlyContainsGzipSubstring() {
		for (String acceptEncoding : new String[] {"x-gzip", "xgzip", "gzipx", "deflate, notgzip;q=1.0"}) {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
			request.addHeader("Accept-Encoding", acceptEncoding);
			Resource resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);

			assertThat(resolved.getDescription()).as(acceptEncoding).isEqualTo(getResource("js/foo.js").getDescription());
			assertThat(resolved).as(acceptEncoding).isNotInstanceOf(HttpResource.class);
		}
	}

	@Test
	public void cacheNotPoisonedByGzipSubstringAcceptEncoding() {
		// a coding merely containing "gzip" resolves (and caches) the plain variant
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
		request.addHeader("Accept-Encoding", "x-gzip");
		Resource resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);
		assertThat(resolved.getDescription()).isEqualTo(getResource("js/foo.js").getDescription());
		assertThat(resolved).isNotInstanceOf(HttpResource.class);

		// a client that accepts gzip still gets the gzipped variant
		request = new MockHttpServletRequest("GET", "/js/foo.js");
		request.addHeader("Accept-Encoding", "gzip, deflate");
		resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);
		assertThat(resolved.getDescription()).isEqualTo(getResource("js/foo.js.gz").getDescription());
		assertThat(resolved).isInstanceOf(HttpResource.class);

		// a client that does not accept gzip gets the plain variant
		request = new MockHttpServletRequest("GET", "/js/foo.js");
		resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);
		assertThat(resolved.getDescription()).isEqualTo(getResource("js/foo.js").getDescription());
		assertThat(resolved).isNotInstanceOf(HttpResource.class);
	}

	@Test
	public void cacheNotPoisonedByUppercaseAcceptEncoding() {
		// an upper case coding resolves (and caches) the gzipped variant
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
		request.addHeader("Accept-Encoding", "GZIP");
		Resource resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);
		assertThat(resolved.getDescription()).isEqualTo(getResource("js/foo.js.gz").getDescription());
		assertThat(resolved).isInstanceOf(HttpResource.class);

		// a client that does not accept gzip must not be served the cached gzipped variant
		request = new MockHttpServletRequest("GET", "/js/foo.js");
		resolved = this.resolver.resolveResource(request, "js/foo.js", this.locations);
		assertThat(resolved.getDescription()).isEqualTo(getResource("js/foo.js").getDescription());
		assertThat(resolved).isNotInstanceOf(HttpResource.class);
	}


	private Resource getResource(String filePath) {
		return new ClassPathResource("test/" + filePath, getClass());
	}

}
