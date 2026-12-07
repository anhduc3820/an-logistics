package vn.anlogistics.tms.dispatch.domain;

/** Một mũi tên của sơ đồ chuyến (tab 2). Điểm đích do {@link Trip#apply} quyết định. */
public sealed interface TripTransition {

    record Dispatch() implements TripTransition {}

    record Recall() implements TripTransition {}

    record Accept() implements TripTransition {}

    record Reject() implements TripTransition {}

    record Start() implements TripTransition {}

    record Transfer() implements TripTransition {}

    record Complete() implements TripTransition {}

    record Cancel() implements TripTransition {}
}
