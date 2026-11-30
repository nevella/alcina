/*
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 * 
 * http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package cc.alcina.framework.gwt.client.remote;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.ui.SuggestOracle;
import com.google.gwt.user.client.ui.SuggestOracle.Response;

import cc.alcina.framework.common.client.domain.search.BindableSearchDefinition;
import cc.alcina.framework.common.client.domain.search.ModelSearchResults;
import cc.alcina.framework.common.client.logic.domaintransform.EntityLocator;
import cc.alcina.framework.common.client.search.SearchDefinition;
import cc.alcina.framework.common.client.service.InstanceQuery;
import cc.alcina.framework.gwt.client.dirndl.model.suggest.Suggestor.StringAsk;
import cc.alcina.framework.gwt.client.gwittir.widget.BoundSuggestBox.BoundSuggestOracleRequest;

/**
 * 
 * @author Nick Reddel
 */
public interface SearchRemoteService extends RemoteService {
	ModelSearchResults searchEntity(EntityLocator locator);

	ModelSearchResults searchModel(BindableSearchDefinition def);

	Response suggest(BoundSuggestOracleRequest request);

	Response suggestCriteria(StringAsk ask, boolean showAllCriteria);

	SearchDefinition populateDisplayText(SearchDefinition searchDefinition);

	public static class SuggestCriteriaResponse {
		public SuggestOracle.Response response;
	}

	public static class PopulateDisplayTextResponse {
		public SearchDefinition searchDefinition;
	}

	public static class PopulateDisplayTextRequest {
		public PopulateDisplayTextRequest(SearchDefinition searchDefinition) {
			this.searchDefinition = searchDefinition;
		}

		public static class Parameter
				extends InstanceQuery.Parameter<PopulateDisplayTextRequest> {
		}

		public SearchDefinition searchDefinition;
	}
}
