package cc.alcina.framework.gwt.client.traversal.layer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.WrappedRuntimeException;
import cc.alcina.framework.common.client.logic.HasBind;
import cc.alcina.framework.common.client.process.GlobalObservable;
import cc.alcina.framework.common.client.process.ProcessObserver;
import cc.alcina.framework.common.client.process.ProcessObservers;
import cc.alcina.framework.common.client.traversal.Selection;
import cc.alcina.framework.common.client.util.AlcinaCollections;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.CommonUtils;
import cc.alcina.framework.common.client.util.Comparators;
import cc.alcina.framework.common.client.util.ConditionalLogger;
import cc.alcina.framework.common.client.util.FormatBuilder;
import cc.alcina.framework.common.client.util.IntPair;
import cc.alcina.framework.common.client.util.traversal.DepthFirstTraversal;
import cc.alcina.framework.gwt.client.traversal.layer.BranchToken.Group;
import cc.alcina.framework.gwt.client.traversal.layer.LayerParser.ParserState;
import cc.alcina.framework.gwt.client.traversal.layer.LayerParser.ParserState.ParserEnvironment;
import cc.alcina.framework.gwtpeer.client.dom.Location;
import cc.alcina.framework.gwtpeer.client.dom.Location.Range;
import cc.alcina.framework.gwtpeer.client.dom.Location.RelativeDirection;
import cc.alcina.framework.gwtpeer.client.dom.Location.TextTraversal;
import cc.alcina.framework.gwtpeer.client.dom.Measure;
import cc.alcina.framework.gwtpeer.client.dom.Measure.Token;

/**
 * <p>
 * A general branching matcher, matching a BNLF grammar composed of arbitrary
 * (not just textual) tokens, which matches sentences composed of tokens
 * (elements of the grammar).
 * 
 * <p>
 * A "sentence" ia a token which is a valid result (generally most tokens will
 * not be sentences).
 * 
 * <p>
 * A leaf token is a token not composed of other tokens
 * 
 * <h3>Debugging matches (at peer.confirmSentenceBranch())</h3>
 * <p>
 * Use branch.toResult().toStructuredString() to get a view of the matched
 * structure
 * <p>
 * Better match strategy (using the branchingparser sequence ui) - use
 * MatchTypeCriterion with type 'had match' - and check for empty final match
 * measures. The issue often isn't the current token, but the prior
 * 
 */
/*
 * -------------------------
 * 
 * GOTCHAS!!
 * 
 * -------------------------
 * 
 * DEBUG - debugging the parser tree - see SequenceObserver
 * 
 * @formatter:off
 * 
 * * Regex boundary matches are dangerous - i.e \A|and|or - since the region
 * matched changes. Generally:
 * 
 * - minimise use
 * - make sure to turn caching off
 * - *must* put at the *end* of the regex - e.g. and|or|\A (since \A will of course match anything)
 * - use GenericTextual.START_OF_RANGE - aka hoist the regex clause to a BP token
 * - make sure you mean START_OF_RANGE and not START_OF_INPUT
 * 
 * * regex order is important
 * 
 * * make ORs (i.e. BRUCE|BOB) higher level if needed (hoist individual regex clauses to a token each from the regex)
 * 
 * if a primitive doesn't match a dom range (e.g. a boundary match such as START_OF_RANGE) - 
 * it *must* return true for  #isNonDomToken
 * 
 * by default a text primitive will not match if the match cursor is at a node-end boundary - 
 * to change this behaviour (which can cause unexpected 'no matches'), use LayerParser#setToNextStartIfAtNodeEnd
 * 
 * * matches are _not_ necessarily in token order (rather, currently, depth) - if the matches are of the same measure
 * 
 * * @formatter:on
 */
/*
 * The naive algorithm is:
 * 
 * Define an object 'branch' which has a method "nextPossibleBranches" which
 * returns all potential valid branches/tokens given the current branch state. A
 * recursive partner to this method returns "nextPossibleLeafBranches"
 * 
 * For input I
 * 
 * Compute all leaf tokens (these can also be - say - string segments in
 * composite token definitions)
 * 
 * Using cursor L - a location in the DOM tree
 * 
 * 
 * Determine the set of possible next leaf tokens - run nextPossibleLeafBranches
 * against all current matching branches and all sentence-initiating branches
 * 
 * Find the next match all leaf tokens in I - their matching measures will have
 * initial locations {M[n,0]}. Note some tokens (say complex, context-free
 * regexes) should use a 'find all matches on first match attempt' strategy
 * 
 * Order the match measures. Only sentence-initiating branches can match
 * locations after L. Update branch state (emitting complete sentence, closing
 * branches, punting initiating branches if after L)
 * 
 * Emitting a sentence will close all branches intersecting the sentence measure
 * 
 * Determining the next L -- that's strategy-based, but the next value should at
 * least be > L
 * 
 * FIXME - parser - this doesn't need to be tied to SelectionTraversal/Layer -
 * refactor out for reuse? But there's a fair bit of support from LayerParser, a
 * look at factoring out suggested maybe more trouble than it's worth
 * 
 * 
 */
/*
 * FIXMEs
 * 
 * isInitial should *mostly* go away, the set of initial tokens should be
 * determined from the first scan (at location 0). Tokens should be able to
 * check parsercontext.checkInitial to match a more complex inital token - such
 * as ' s ?\d+' instead of ' ' if needed
 */
public class BranchingParser {
	int branchSizeLimit = Integer.MAX_VALUE;

	public static transient boolean debugLoggingEnabled;

	State state;

	ParserEnvironment env;

	LayerParserPeer peer;

	LayerParser layerParser;

	List<BranchToken> rootTokens;

	List<BranchToken> lookaheadExternalTokens;

	ParserState parserState;

	ConditionalLogger conditionalLogger;

	List<Group> sentenceGroups;

	List<BranchToken> primitiveTokens;

	List<BranchToken> primitiveInitialTokens;

	List<BranchToken> lookaheadTokens;

	public static class BranchNode {
		public Branch branch;

		public Measure match;

		BranchNode(Branch branch) {
			this.branch = branch;
		}

		@Override
		public String toString() {
			return Ax.format("%s :: %s", branch, match);
		}

		public List<Branch> getReachableBranches(int maxDistance) {
			List<Branch> result = new ArrayList<>();
			Branch revCursor = branch;
			Branch fwdCursor = branch;
			for (int idx = 0; idx < maxDistance; idx++) {
				if (revCursor != null) {
					result.add(revCursor);
					revCursor = revCursor.predecessor;
				}
				if (fwdCursor != null) {
					result.add(fwdCursor);
					fwdCursor = fwdCursor.succesor;
				}
			}
			return result;
		}
	}

	Logger logger;

	BranchingParser(LayerParser layerParser) {
		this.layerParser = layerParser;
		parserState = layerParser.parserState;
		peer = layerParser.parserPeer;
		branchSizeLimit = peer.getBranchSizeLimit();
		logger = LoggerFactory.getLogger(getClass());
		conditionalLogger = new ConditionalLogger(logger,
				this::isDebugLoggingEnabled);
	}

	void computeInvariants() {
		rootTokens = (List) layerParser.parserPeer.tokens;
		lookaheadExternalTokens = (List) layerParser.parserPeer.lookaheadTokens;
		sentenceGroups = rootTokens.stream().map(Group::of)
				.collect(Collectors.toList());
		sentenceGroups.forEach(
				g -> conditionalLogger.debug("sentence group: {}", () -> g));
		primitiveTokens = sentenceGroups.stream()
				.flatMap(Group::primitiveTokens).distinct()
				.collect(Collectors.toList());
		primitiveInitialTokens = sentenceGroups.stream()
				.flatMap(Group::primitiveTokens).distinct()
				.filter(BranchToken::isInitial).collect(Collectors.toList());
		lookaheadTokens = Stream.concat(lookaheadExternalTokens.stream(),
				primitiveInitialTokens.stream()).toList();
	}

	boolean isDebugLoggingEnabled() {
		return debugLoggingEnabled;
	}

	void parse(ParserEnvironment env) {
		try {
			parserObserver = new ParserObserver(
					peer.getBranchingParserObserverAttributes());
			sequenceObserver = new SequenceObserver();
			parserObserver.bind();
			sequenceObserver.bind();
			parse0(env);
			new Exit().publish();
		} finally {
			sequenceObserver.unbind();
			parserObserver.unbind();
		}
	}

	ParserObserver parserObserver;

	SequenceObserver sequenceObserver;

	/*
	to visualise in a devconsole:
	
	@formatter:off
		//BranchingParserNodeSequence.observe();
		BranchingParserNodeSearchDefinition def = new BranchingParserNodeSearchDefinition();
		SequencePlace place = new SequencePlace();
		place.search = def;
		place.instanceQuery = BranchingParserNodeSequence
				.createInstanceQuery();
		Ax.out(place.toHrefString());

		...
		
[console]/seq#sequence/instanceQuery.querytype=cc.alcina.framework.servlet.component.sequence.branch.BranchingParserNodeSequence:search.bpnsd.text=+


	@formatter:on
	*/
	public static class SequenceObserver implements HasBind {
		public static boolean observe;

		private BranchEntryObserver branchEntryObserver;

		private SentenceMatchObserver sentenceMatchObserver;

		boolean isObserve() {
			return observe;
		}

		Map<Branch, BranchNode> branchNodes;

		int tlBranchCount;

		int branchCount;

		class BranchEntryObserver
				implements ProcessObserver<BranchingParser.BeforeBranchEntry> {
			@Override
			public void topicPublished(BeforeBranchEntry message) {
				if (branchNodes == null) {
					return;
				}
				branchCount++;
				branchNodes.put(message.branch, new BranchNode(message.branch));
				if (message.branch.parent == null) {
					tlBranchCount++;
				}
			}
		}

		class SentenceMatchObserver
				implements ProcessObserver<BranchingParser.SentenceMatch> {
			@Override
			public void topicPublished(SentenceMatch message) {
				branchNodes.get(message.branch).match = message.measure;
			}
		}

		@Override
		public void bind() {
			if (isObserve()) {
				branchEntryObserver = new BranchEntryObserver();
				sentenceMatchObserver = new SentenceMatchObserver();
				branchEntryObserver.bind();
				sentenceMatchObserver.bind();
				branchNodes = AlcinaCollections.newHashMap();
			}
		}

		@Override
		public void unbind() {
			if (isObserve()) {
				branchEntryObserver.unbind();
				sentenceMatchObserver.unbind();
			}
		}
	}

	public static class ParserObserver implements HasBind {
		Attributes attributes;

		public static class Attributes {
			/**
			 * the rnages to log
			 */
			public List<IntPair> logRanges;

			public ObserverType observerType = ObserverType.MATCH;

			public enum ObserverType {
				MATCH;
			}
		}

		public ParserObserver(Attributes attributes) {
			this.attributes = attributes;
			branchEntryObserver = new BranchEntryObserver();
			tokenMatchObserver = new TokenMatchObserver();
			sentenceMatchObserver = new SentenceMatchObserver();
		}

		boolean isObserve(Location location) {
			return attributes.logRanges.stream()
					.anyMatch(intPair -> intPair.contains(location.getIndex()));
		}

		class BranchEntryObserver
				implements ProcessObserver<BranchingParser.BeforeBranchEntry> {
			@Override
			public void topicPublished(BeforeBranchEntry message) {
				if (isObserve(message.getParserState().location)
						&& (message.branch.parent == null)) {
					String logMessageString = Ax.format("[Entry] %s :: %s",
							message.branch.location.toLocationSnapshot()
									.asTreeIndexTextIndexPair(),
							message.branch.toString());
					Ax.out(logMessageString);
				}
			}
		}

		class TokenMatchObserver
				implements ProcessObserver<BranchingParser.TokenMatch> {
			@Override
			public void topicPublished(TokenMatch message) {
				if (isObserve(message.getParserState().location)) {
					String logMessageString = Ax.format(
							"[Token match] %s :: %s :: %s :: %s ",
							message.match.start.toLocationSnapshot()
									.asTreeIndexTextIndexPair(),
							message.token, message.match.toLocationString(),
							message.branch.toAncestorString());
					Ax.out(logMessageString);
				}
			}
		}

		class SentenceMatchObserver
				implements ProcessObserver<BranchingParser.SentenceMatch> {
			@Override
			public void topicPublished(SentenceMatch message) {
				if (isObserve(message.getParserState().location)) {
					String logMessageString = Ax.format(
							"[Sentence match] %s :: %s  ",
							message.measure.toIntPair(),
							message.branch.toResult().toStructuredString());
					Ax.out(logMessageString);
				}
			}
		}

		BranchEntryObserver branchEntryObserver;

		TokenMatchObserver tokenMatchObserver;

		SentenceMatchObserver sentenceMatchObserver;

		@Override
		public void bind() {
			if (attributes.logRanges != null) {
				branchEntryObserver.bind();
				tokenMatchObserver.bind();
				sentenceMatchObserver.bind();
			}
		}

		@Override
		public void unbind() {
			if (attributes.logRanges != null) {
				branchEntryObserver.unbind();
				tokenMatchObserver.unbind();
				sentenceMatchObserver.unbind();
			}
		}
	}

	void parse0(ParserEnvironment env) {
		this.env = env;
		this.state = new State();
		computeInvariants();
		while (parserState.location != null && !env.afterTraversalBoundary.get()
				&& !parserState.finished) {
			state.onBeforeTokenMatch();
			if (peer.filter == null || peer.filter.test(parserState.location)) {
				if (layerParser.forwardsTraversalOrder
						&& layerParser.lookahead) {
					state.computeFirstMatchedLocation();
					Measure next = state.lookaheadMatches.minimalNext;
					if (next != null) {
						/*
						 * Move the location/cursor to this match iff it's an
						 * offset within the current text node. If there is such
						 * a match, post-branch evaluation movement changes - to
						 * be 'go to next char' rather than 'go to next
						 * location'
						 */
						if (next.start.getTreeIndex() == parserState.location
								.getTreeIndex()) {
							parserState.location = next.start;
						} else {
							state.lookaheadMatches.nextLocationAfterNoMatch = null;
						}
					}
				}
				state.evaluateBranches();
			}
			/*
			 * Location advancement is more complex with partial matches
			 */
			if (parserState.bestMatch != null) {
				parserState.matches.add(parserState.bestMatch);
				parserState.matchesByToken.add(parserState.bestMatch.token,
						parserState.bestMatch);
				parserState.sentenceBranches.add(state.bestMatch);
				parserState.topicSentenceMatched.signal();
				parserState.location = env.successorFollowingMatch
						.get(parserState.bestMatch);
				peer.onSentenceMatched(state.bestMatch,
						state.matchedSentenceBranches);
				new SentenceMatch(state.bestMatch, parserState.bestMatch)
						.publish();
			} else {
				parserState.location = env.successorFollowingNoMatch
						.get(state.lookaheadMatches);
			}
		}
	}

	public class BeforeBranchEntry implements GlobalObservable.Debug {
		public Branch branch;

		public BeforeBranchEntry(Branch branch) {
			this.branch = branch;
		}

		public ParserState getParserState() {
			return parserState;
		}
	}

	public class BeforeTokenMatch implements GlobalObservable.Debug {
		public Branch branch;

		public Token token;

		public BeforeTokenMatch(Branch branch, Token token) {
			this.branch = branch;
			this.token = token;
		}

		public ParserState getParserState() {
			return parserState;
		}
	}

	public class TokenMatch implements GlobalObservable.Debug {
		public Branch branch;

		public Token token;

		public Measure match;

		public TokenMatch(Branch branch, Measure match, Token token) {
			this.branch = branch;
			this.match = match;
			this.token = token;
		}

		public ParserState getParserState() {
			return parserState;
		}
	}

	public class SentenceMatch implements GlobalObservable.Debug {
		public Branch branch;

		public Measure measure;

		public SentenceMatch(Branch branch, Measure measure) {
			this.branch = branch;
			this.measure = measure;
		}

		public ParserState getParserState() {
			return parserState;
		}
	}

	public class Exit implements GlobalObservable.Debug {
		public Exit() {
		}

		public List<BranchNode> getNodes() {
			return sequenceObserver.branchNodes.values().stream().toList();
		}
	}

	public static class BranchSelection extends MeasureSelection {
		public BranchSelection(Selection parent, Branch branch) {
			super(parent, branch.match);
			branch.match.setData(branch);
		}

		public BranchingParser.Branch getBranch() {
			return (Branch) get().getData();
		}
	}

	/*
	 * A sequence of matches satisfying the structural (Group) constraints at a
	 * given Location
	 * 
	 */
	public class Branch implements Cloneable {
		// immutable
		public Branch parent;

		Branch predecessor;

		Branch succesor;

		public Location location;

		public Group group;

		public Measure match;

		int indexInGroup;

		int repetitionIndex;
		// mutable

		int childBranchesSatisfied;

		int childBranchesReturned;

		boolean backtracking;

		/**
		 * BP clients can store model objects corresponding to the Branch here,
		 * for later visualisation
		 */
		public Object userData;

		Branch(Branch parent, Branch predecessor, Group group, int indexInGroup,
				int repetitionIndex) {
			this.parent = parent;
			this.predecessor = predecessor;
			this.location = predecessor.location;
			this.group = group;
			this.indexInGroup = indexInGroup;
			this.repetitionIndex = repetitionIndex;
		}

		// top-level (sentence matcher) constructor
		Branch(Group group, Location location) {
			this.group = group;
			this.location = location;
		}

		void emitBranch(Branch parent, Branch predecessor, Group group,
				int indexInGroup, int repetitionIndex) {
			Branch branch = new Branch(parent, predecessor, group, indexInGroup,
					repetitionIndex);
			if (predecessor != null) {
				predecessor.succesor = branch;
			}
			if (predecessor.match != null) {
				branch.location = env.successorFollowingMatch
						.get(predecessor.match);
			}
			state.edgeBranches.add(branch);
		}

		void enter() {
			ProcessObservers.publish(BeforeBranchEntry.class,
					() -> new BeforeBranchEntry(this));
			if (!isComplete()) {
				// try descent or token match
				if (group.isComplex()) {
					switch (group.order) {
					case ANY:
						group.groups.forEach(g -> {
							emitBranch(this, this, g, 0, 0);
						});
						break;
					case SEQUENCE:
						emitBranch(this, this, group.groups.get(indexInGroup),
								0, 0);
						break;
					}
				} else {
					ProcessObservers.publish(BeforeTokenMatch.class,
							() -> new BeforeTokenMatch(this, group.token));
					Measure match = parserState.match(location, group.token);
					boolean matchesLocation = false;
					if (match != null) {
						boolean testMeasureEnd = !layerParser.forwardsTraversalOrder
								&& !location.getContainingNode().isText();
						if (getMostRecentMatchedMeasure() == null) {
							/*
							 * this is the first matching non-complex token
							 */
							matchesLocation = true;
						} else {
							/*
							 * This is a little tricky. For the purposes of
							 * continuation of a branch (match), just check
							 * indexes are contiguous. Otherwise node
							 * containment will cause contiguous _text_ runs to
							 * not be continuous - and thus fail the sequence
							 */
							matchesLocation = Objects.equals(
									testMeasureEnd ? match.end.getIndex()
											: match.start.getIndex(),
									location.getIndex());
						}
					}
					if (group.negated) {
						if (matchesLocation) {
							onTokenNotMatched();
						} else {
							Location end = match == null ? env.boundary
									: match.start;
							Location.Range range = new Location.Range(location,
									end);
							// ensure end is the deepest node
							range = range.toDeepestCommonNode();
							range = new Location.Range(location, range.end);
							Measure negatedMatch = Measure.fromRange(range,
									group.token);
							negatedMatch.setData(Measure.NEGATED_MATCH);
							onTokenMatched(negatedMatch);
						}
					} else {
						if (matchesLocation) {
							onTokenMatched(match);
						} else {
							onTokenNotMatched();
						}
					}
				}
			}
			// never true for a primitive branch
			if (isSatisfied()) {
				BranchToken matchToken = group.token;
				if (matchToken == null) {
					// state.location movement (advance) behaviour will change
					// depending on whether the group is a primitive child
					// container and the primitive child is non-dom
					matchToken = BranchToken.Standard.ANON;
					if (predecessor != null && predecessor.parent != null
							&& predecessor.parent.group == group
							&& predecessor.predecessor.group == group
							&& predecessor.match != null) {
						// it's a sole-child, check the match
						if (((BranchToken) predecessor.match.token)
								.isNonDomToken()) {
							matchToken = BranchToken.Standard.ANON_NON_DOM;
						}
					}
				}
				/*
				 * generate the containing measure by traversing to the start of
				 * the group repetition to determine the start + end measures
				 */
				// only match on rep > 0 (zero will satisfy a zero-or-more
				// group, but won't have a match)
				if (repetitionIndex != 0) {
					Range start = null;
					Range end = null;
					Branch cursor = this;
					Branch matchParent = null;
					for (;;) {
						cursor = cursor.predecessor;
						if ((cursor.group == group
								&& cursor.indexInGroup == 0)) {
							matchParent = cursor;
							break;
						}
					}
					cursor = this;
					for (;;) {
						cursor = cursor.predecessor;
						if (cursor.match != null
								&& cursor.parent.parent == matchParent.parent) {
							if (end == null) {
								end = cursor.match;
							}
							start = cursor.match;
						}
						if ((cursor.group == group
								&& cursor.indexInGroup == 0)) {
							break;
						}
					}
					Location.Range range = Location.Range
							.fromPossiblyReversedEndpoints(start, end);
					match = Measure.fromRange(range, matchToken);
				}
				if (parent == null) {
					if (peer.confirmSentenceBranch(this)) {
						conditionalLogger.debug(
								"Emitted sentence match : {} - '{}'",
								() -> new Object[] { match,
										toResult().root.match.toTextString() });
						state.matchedSentenceBranches.add(this);
					} else {
						conditionalLogger.debug(
								"Did not sentence match (lookahead/behind): {} - '{}'",
								() -> new Object[] { match,
										toResult().root.match.toTextString() });
					}
				} else {
					parent.onChildSatisfied(this);
				}
			} else {
				if (backtracking) {
					// backtrack to the last child of the previous entry in
					// the group
					Branch cursor = this;
					while (true) {
						cursor = cursor.predecessor;
						if (cursor == null) {
							// backtracking finished
							break;
						} else if (cursor == parent) {
							parent.onChildNotSatisfied(this);
							break;
						} else if (!cursor.backtracking) {
							cursor.backtracking = true;
							state.edgeBranches.add(cursor);
							break;
						}
					}
				}
			}
		}

		BranchToken getBranchToken() {
			return group.token;
		}

		public Measure getMostRecentMatchedMeasure() {
			Branch cursor = this;
			while (cursor != null) {
				if (cursor.match != null) {
					return cursor.match;
				}
				cursor = cursor.predecessor;
			}
			return null;
		}

		/*
		 * A completed branch can not be extended (matched to tokens, which
		 * implies group descent if this branch is non-primitive) for a given
		 * backtracking state
		 * 
		 */
		boolean isComplete() {
			switch (group.quantifier) {
			case POSSESSIVE:
				return backtracking ? true : repetitionIndex == group.max;
			case GREEDY:
				return backtracking ? true : repetitionIndex == group.max;
			case RELUCTANT:
				return backtracking ? repetitionIndex == group.max
						: repetitionIndex == group.min;
			default:
				throw new UnsupportedOperationException();
			}
		}

		/*
		 * A branch is satisfied if it is at index 0 and the repition count is
		 * >= group.min
		 */
		boolean isSatisfied() {
			if (indexInGroup != 0) {
				return false;
			}
			if (repetitionIndex < group.min) {
				return false;
			}
			switch (group.quantifier) {
			case POSSESSIVE:
				if (backtracking) {
					// possessive groups don't backtrack
					return false;
				} else {
					return repetitionIndex == group.max;
				}
			case GREEDY:
				return backtracking ? repetitionIndex != group.max
						: repetitionIndex == group.max;
			case RELUCTANT:
				return backtracking ? repetitionIndex != group.min
						: repetitionIndex == group.min;
			default:
				throw new UnsupportedOperationException();
			}
		}

		/*
		 * Test as to whether the branch should emit a backtracking
		 * branch/onchildnotsatisfied
		 */
		void onChildNotSatisfied(Branch child) {
			childBranchesReturned++;
			boolean notSatisfied = false;
			switch (group.order) {
			case ANY:
				notSatisfied = childBranchesSatisfied == 0
						&& childBranchesReturned == group.groups.size();
				break;
			case SEQUENCE:
				notSatisfied = true;
				break;
			}
			if (!notSatisfied) {
				return;
			}
			Branch cursor = this;
			while (cursor != null) {
				if (!cursor.backtracking) {
					cursor.backtracking = true;
					state.edgeBranches.add(cursor);
					return;
				}
				cursor = cursor.predecessor;
			}
		}

		void onChildSatisfied(Branch child) {
			childBranchesSatisfied++;
			childBranchesReturned++;
			int nextIndexInGroup = indexInGroup + 1;
			int nextRepetitionIndex = repetitionIndex;
			if (nextIndexInGroup == group.getTermCount()) {
				nextIndexInGroup = 0;
				nextRepetitionIndex++;
			}
			emitBranch(parent, child, group, nextIndexInGroup,
					nextRepetitionIndex);
		}

		void onTokenMatched(Measure match) {
			this.match = match;
			conditionalLogger.debug("Matched: {}{}", () -> new Object[] {
					group.negated ? "!" : "", match.toTokenRangeTextString() });
			ProcessObservers.publish(TokenMatch.class,
					() -> new TokenMatch(this, match, group.token));
			parent.onChildSatisfied(this);
		}

		void onTokenNotMatched() {
			if (backtracking) {
				return;
			}
			parent.onChildNotSatisfied(this);
		}

		/**
		 * Used by process observer debuggers
		 * 
		 * @return prior matches, determined by walking the predecessor chain
		 */
		public Stream<Measure> priorMatches() {
			List<Measure> matches = new ArrayList<>();
			Branch cursor = this;
			while (cursor != null) {
				matches.add(cursor.match);
				cursor = cursor.predecessor;
			}
			return matches.stream().filter(Objects::nonNull).distinct();
		}

		public Result toResult() {
			return new Result(this);
		}

		@Override
		public String toString() {
			String leafMatch = match != null ? Ax.format(" %s", match) : "";
			String dir = backtracking ? "<" : ">";
			return Ax.format("%s %s [%s][%s]%s", dir, group, repetitionIndex,
					indexInGroup, leafMatch);
		}

		public String toAncestorString() {
			FormatBuilder format = new FormatBuilder().separator(" <= ");
			Branch cursor = this;
			while (cursor != null) {
				format.append(cursor);
				cursor = cursor.parent;
			}
			return format.toString();
		}

		public String toStructuredAncestorString() {
			List<Branch> chain = new ArrayList<>();
			Branch cursor = this;
			while (cursor != null) {
				chain.add(0, cursor);
				cursor = cursor.parent;
			}
			FormatBuilder format = new FormatBuilder();
			chain.forEach(b -> {
				format.indent(b.depth());
				format.line(b);
			});
			return format.toString();
		}

		public String toStructuredPredecessorString() {
			List<Branch> chain = new ArrayList<>();
			Branch cursor = this;
			while (cursor != null) {
				chain.add(0, cursor);
				cursor = cursor.predecessor;
			}
			FormatBuilder format = new FormatBuilder();
			chain.forEach(b -> {
				format.indent(b.depth());
				format.line(b);
			});
			return format.toString();
		}

		int depth() {
			int depth = 0;
			Branch cursor = this;
			while (cursor != null) {
				depth++;
				cursor = cursor.parent;
			}
			return depth;
		}

		public Branch root() {
			Branch cursor = this;
			while (cursor.parent != null) {
				cursor = cursor.parent;
			}
			return cursor;
		}

		public int length() {
			Branch cursor = this;
			int length = 0;
			while (cursor.parent != null) {
				cursor = cursor.parent;
				length++;
			}
			return length;
		}

		public Stream<Branch> selfAndPrecdecessors() {
			List<Branch> result = new ArrayList<>();
			Branch cursor = this;
			do {
				result.add(cursor);
				cursor = cursor.parent;
			} while (cursor != null);
			return result.stream();
		}

		protected Branch clone() {
			try {
				return (Branch) super.clone();
			} catch (Exception e) {
				throw WrappedRuntimeException.wrap(e);
			}
		}

		class Projector {
			Predicate<Token> filter;

			Projector(Predicate<Token> filter) {
				this.filter = filter;
			}

			Map<Branch, Branch> projected = new LinkedHashMap<>();

			Branch project() {
				Measure rootMeasure = match;
				{
					/*
					 * init projected
					 */
					Branch cursor = Branch.this;
					do {
						projected.put(cursor, cursor.clone());
						cursor = cursor.predecessor;
					} while (cursor != null);
				}
				/*
				 * fixup refs
				 */
				projected.values().forEach(branch -> {
					branch.parent = projected.get(branch.parent);
					branch.predecessor = projected.get(branch.predecessor);
					branch.succesor = projected.get(branch.succesor);
					branch.location = branch.location == null ? null
							: branch.location.clone();
					branch.match = branch.match == null ? null
							: branch.match.clone();
				});
				/*
				 * determine elisions (if any)
				 */
				List<Branch> elided = projected.values().stream().filter(
						b -> b.match != null && filter.test(b.match.token))
						.toList();
				elided.forEach(branch -> {
					Preconditions.checkArgument(branch.match.start
							.getIndex() == rootMeasure.start.getIndex()
							|| branch.match.end.getIndex() == rootMeasure.end
									.getIndex());
					if (branch.match.start.getIndex() == rootMeasure.start
							.getIndex()) {
						Preconditions.checkState(startElided == null);
						startElided = branch;
					} else if (branch.match.end.equals(rootMeasure.end)) {
						Preconditions.checkState(endElided == null);
						endElided = branch;
					}
				});
				Location start = startElided == null ? rootMeasure.start
						: startElided.match.end;
				Location end = endElided == null ? rootMeasure.end
						: endElided.match.start;
				Range truncator = new Range(start, end);
				projected.values().forEach(branch -> {
					branch.match = truncator.truncate(branch.match);
				});
				return projected.get(Branch.this);
			}

			Branch startElided = null;

			Branch endElided = null;
		}

		public Branch projectFiltered(Predicate<Token> filter) {
			return new Projector(filter).project();
		}

		public String toIndentString() {
			return CommonUtils.padStringLeft("", depth(), '\u00A0')
					+ toString();
		}
	}

	/*
	 * Order by start-low, end-high
	 */
	class BranchOrdering implements Comparator<Branch> {
		@Override
		public int compare(Branch o1, Branch o2) {
			Measure m1 = o1.match;
			Measure m2 = o2.match;
			{
				int cmp = m1.start.compareTo(m2.start);
				if (cmp != 0) {
					return cmp;
				}
			}
			{
				int cmp = m1.end.compareTo(m2.end);
				if (cmp != 0) {
					return -cmp;
				}
			}
			return 0;
		}
	}

	public static class Result implements Comparable<Result> {
		public Result parent;

		Map<BranchLocation, Entry> branchEntry = AlcinaCollections.newHashMap();

		Map<Group, Integer> groupIndicies = AlcinaCollections.newHashMap();

		public Entry root;

		Branch branch;

		Result(Branch branch) {
			this.branch = branch;
			Branch cursor = branch;
			populate();
			stream().filter(r -> r.match == null).forEach(r -> {
				if (r.children.isEmpty()) {
					// zero-length anon group, ignore
				} else {
					Entry first = r.children.stream()
							.filter(r2 -> r2.match != null).findFirst()
							.orElse(null);
					if (first == null) {
						// TODO - repeated application of this process may work?
					} else {
						Entry last = r.children.stream()
								.filter(r2 -> r2.match != null)
								.reduce(Ax.last()).orElse(null);
						Range range = Range.fromPossiblyReversedEndpoints(
								first.match, last.match);
						r.match = Measure.fromRange(range,
								BranchToken.Standard.ANON);
					}
				}
			});
		}

		@Override
		public int compareTo(Result o) {
			Branch b1 = branch;
			Branch b2 = o.branch;
			Preconditions.checkArgument(b1.group == b2.group);
			{
				int cmp = b1.repetitionIndex - b2.repetitionIndex;
				if (cmp != 0) {
					return cmp;
				}
			}
			return b1.indexInGroup - b2.indexInGroup;
		}

		int depth() {
			int depth = 0;
			Result cursor = this;
			while (cursor.parent != null) {
				cursor = cursor.parent;
				depth++;
			}
			return depth;
		}

		Entry ensureEntry(Branch cursor) {
			Entry entry = ensureEntry0(cursor, 0);
			if (cursor.match != null) {
				// if cursor is at repetitionIndex zero, it will be a leaf, so
				// the match applies to it,
				// otherwise to the repetition index predecessor
				if (cursor.repetitionIndex == 0) {
					entry.match = cursor.match;
				} else {
					Entry matchRecipient = ensureEntry0(cursor, -1);
					Preconditions.checkState(matchRecipient.match == null);
					matchRecipient.match = cursor.match;
				}
			}
			if (cursor.parent != null && entry.parent == null) {
				entry.parent = ensureEntry0(cursor.parent, 0);
				entry.parent.children.add(0, entry);
			}
			return entry;
		}

		Entry ensureEntry0(Branch cursor, int repetitionIndexOffset) {
			BranchLocation branchLocation = new BranchLocation(cursor,
					repetitionIndexOffset);
			return branchEntry.computeIfAbsent(branchLocation, Entry::new);
		}

		public Measure measure(Token token) {
			List<Measure> list = measures(token).collect(Collectors.toList());
			Preconditions.checkState(list.size() < 2);
			return Ax.first(list);
		}

		public boolean has(Token token) {
			return measures(token).count() > 0;
		}

		public Stream<Measure> measures() {
			return stream().filter(e -> !e.isNegated() && e.match != null)
					// the root result will occur twice, so dedupe
					.map(e -> e.match).distinct();
		}

		public Stream<Measure> measures(Token token) {
			return measures().filter(m -> m.token == token);
		}

		void populate() {
			Branch cursor = branch;
			while (true) {
				Entry entry = ensureEntry(cursor);
				cursor = cursor.predecessor;
				if (cursor == null) {
					root = entry;
					break;
				}
			}
		}

		public Measure rootMeasure() {
			return measures().findFirst().get();
		}

		public Stream<Entry> stream() {
			return new DepthFirstTraversal<>(root, Entry::children).stream();
		}

		public String toStructuredString() {
			FormatBuilder builder = new FormatBuilder();
			stream().filter(r -> r.match != null).forEach(r -> {
				builder.indent((r.depth() - 1) * 2);
				Measure measure = r.match;
				String negated = r.isNegated() ? "!" : "";
				builder.line("%s%s", negated, measure);
			});
			return builder.toString();
		}

		public class BranchLocation {
			List<LevelLocation> locations = new ArrayList<>();

			int hash = 0;

			BranchLocation(Branch branch, int repetitionIndexOffset) {
				Branch cursor = branch;
				while (cursor != null) {
					locations.add(
							new LevelLocation(cursor, repetitionIndexOffset));
					repetitionIndexOffset = 0;
					cursor = cursor.parent;
				}
				Collections.reverse(locations);
			}

			public int depth() {
				return locations.size() - 1;
			}

			@Override
			public boolean equals(Object obj) {
				if (obj instanceof BranchLocation) {
					BranchLocation o = (BranchLocation) obj;
					return locations.equals(o.locations);
				} else {
					return false;
				}
			}

			Group group() {
				return Ax.last(locations).group;
			}

			int groupIndex(Group group) {
				return groupIndicies.computeIfAbsent(group,
						g -> groupIndicies.size());
			}

			@Override
			public int hashCode() {
				if (hash == 0) {
					hash = locations.hashCode();
					if (hash == 0) {
						hash = -1;
					}
				}
				return hash;
			}

			@Override
			public String toString() {
				return locations.toString();
			}

			class LevelLocation {
				Group group;

				int indexInGroup;

				int repetitionIndex;

				public Branch branch;

				LevelLocation(Branch branch, int repetitionIndexOffset) {
					this.branch = branch;
					group = branch.group;
					indexInGroup = branch.indexInGroup;
					repetitionIndex = branch.repetitionIndex
							+ repetitionIndexOffset;
				}

				@Override
				public boolean equals(Object obj) {
					if (obj instanceof LevelLocation) {
						LevelLocation o = (LevelLocation) obj;
						return Ax.equals(group, o.group, indexInGroup,
								o.indexInGroup, repetitionIndex,
								o.repetitionIndex);
					} else {
						return false;
					}
				}

				@Override
				public int hashCode() {
					return Objects.hash(group, indexInGroup, repetitionIndex);
				}

				@Override
				public String toString() {
					return Ax.format("[%s,%s,%s]", groupIndex(group),
							repetitionIndex, indexInGroup);
				}
			}
		}

		public class Entry {
			public BranchLocation branchLocation;

			public Entry parent;

			public List<Entry> children = new LinkedList<>();

			public Measure match;

			public Branch getLastBranch() {
				return Ax.last(branchLocation.locations).branch;
			}

			Entry(BranchLocation branchLocation) {
				this.branchLocation = branchLocation;
			}

			List<Entry> children() {
				return children;
			}

			public int depth() {
				return branchLocation.depth();
			}

			public boolean isNegated() {
				return branchLocation.group().negated;
			}

			@Override
			public String toString() {
				return Ax.format("%s - %s children - %s", branchLocation,
						children.size(), match);
			}

			public boolean isToken(BranchToken token) {
				return match.token == token;
			}

			public Stream<Entry> stream() {
				return new DepthFirstTraversal<>(this, Entry::children)
						.stream();
			}
		}

		public String text(Token token) {
			return measure(token).text();
		}
	}

	class State {
		List<Branch> edgeBranches = new LinkedList<>();

		List<Branch> matchedSentenceBranches = new ArrayList<>();

		Branch bestMatch;

		Branch evaluatingBranch;

		LookaheadMatches lookaheadMatches;

		void computeFirstMatchedLocation() {
			lookaheadMatches = new LookaheadMatches();
		}

		void evaluateBranches() {
			conditionalLogger.debug("Evaluating at location {}",
					() -> parserState.location);
			conditionalLogger.debug("Text at location: {}",
					() -> Ax.trim(parserState.inputContent().toString(), 400));
			matchedSentenceBranches.clear();
			sentenceGroups.stream()
					.map(g -> new Branch(g, parserState.location))
					.forEach(edgeBranches::add);
			while (edgeBranches.size() > 0
					&& edgeBranches.size() < branchSizeLimit) {
				Branch branch = edgeBranches.remove(0);
				conditionalLogger.debug("Entering branch {} at {}",
						() -> new Object[] { branch, branch.location });
				evaluatingBranch = branch;
				branch.enter();
				evaluatingBranch = null;
			}
			if (edgeBranches.size() == branchSizeLimit) {
				// FIXME - traversal - emit warning observable
				Ax.err("Exiting eval branches - max branches exceeded - %s",
						branchSizeLimit);
			}
			bestMatch = matchedSentenceBranches.stream()
					.sorted(new BranchOrdering()).findFirst().orElse(null);
			if (bestMatch != null) {
				parserState.bestMatch = bestMatch.match;
			}
		}

		void onBeforeTokenMatch() {
			parserState.onBeforeTokenMatch();
			lookaheadMatches = null;
		}

		class LookaheadMatches {
			List<Measure> matches;

			Measure minimalNext;

			// if this is null, use standard next location test
			Location nextLocationAfterNoMatch;

			LookaheadMatches() {
				if (layerParser.lookahead) {
					matches = lookaheadTokens.stream().map(parserState::match)
							.filter(Objects::nonNull).sorted()
							.collect(Collectors.toList());
				}
				minimalNext = Ax.first(matches);
				if (minimalNext != null) {
					Location after = nextLocationAfterNoMatch();
					if (after.equals(parserState.location)
							|| after.getTreeIndex() != parserState.location
									.getTreeIndex()) {
						after = null;
					} else {
						if (after.isAtNodeEnd() && after.isTextNode()) {
							after = after.relativeLocation(
									RelativeDirection.NEXT_LOCATION,
									TextTraversal.EXIT_NODE);
						}
					}
					nextLocationAfterNoMatch = after;
				}
			}

			Location nextLocationAfterNoMatch() {
				// return min :(end of(measures which start at location)) -
				// (start of (measures which start after location))
				Location endOfStartingAtCurrentLocation = matches.stream()
						.filter(m -> m.start.equals(minimalNext.start))
						.map(m -> m.end).findFirst().get();
				Optional<Location> startOfStartingAfterCurrentLocation = matches
						.stream()
						.filter(m -> m.start.isAfter(minimalNext.start))
						.map(m -> m.start).findFirst();
				return startOfStartingAfterCurrentLocation
						.map(s -> Comparators.min(
								endOfStartingAtCurrentLocation,
								startOfStartingAfterCurrentLocation.get()))
						.orElse(endOfStartingAtCurrentLocation);
			}
		}
	}
}
