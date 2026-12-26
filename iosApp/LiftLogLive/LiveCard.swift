import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

// The lock-screen workout card: workout time, the rest countdown with -15 / +15 / Skip,
// and the next set with a button to tick it. Colours match the app's Volt theme.

private let lime = Color(red: 0x95 / 255.0, green: 0xE5 / 255.0, blue: 0x34 / 255.0)
private let ink = Color(red: 0x0E / 255.0, green: 0x0F / 255.0, blue: 0x0C / 255.0)
private let surface = Color.white.opacity(0.12)
private let muted = Color.white.opacity(0.65)

@main
struct LiftLogLiveBundle: WidgetBundle {
    var body: some Widget { WorkoutCard() }
}

struct WorkoutCard: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: WorkoutAttributes.self) { ctx in
            LockCard(s: ctx.state)
                .activityBackgroundTint(ink)
                .activitySystemActionForegroundColor(lime)
        } dynamicIsland: { ctx in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Text(ctx.state.title).font(.headline).foregroundColor(.white).lineLimit(1)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    MainTimer(s: ctx.state).font(.title3.weight(.bold).monospacedDigit())
                }
                DynamicIslandExpandedRegion(.bottom) {
                    NextSet(s: ctx.state)
                }
            } compactLeading: {
                Image(systemName: ctx.state.restEnd == nil ? "dumbbell.fill" : "timer").foregroundColor(lime)
            } compactTrailing: {
                MainTimer(s: ctx.state).font(.caption.weight(.semibold).monospacedDigit()).frame(maxWidth: 52)
            } minimal: {
                Image(systemName: ctx.state.restEnd == nil ? "dumbbell.fill" : "timer").foregroundColor(lime)
            }
        }
    }
}

/// The rest countdown while resting, otherwise the workout clock.
private struct MainTimer: View {
    let s: WorkoutAttributes.ContentState
    var body: some View {
        if let end = s.restEnd {
            Text(timerInterval: min(Date(), end)...end, countsDown: true).foregroundColor(lime).multilineTextAlignment(.trailing)
        } else {
            Text(s.start, style: .timer).foregroundColor(.white).multilineTextAlignment(.trailing)
        }
    }
}

private struct NextSet: View {
    let s: WorkoutAttributes.ContentState
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if s.exName.isEmpty {
                Text("All sets done").font(.subheadline.weight(.semibold)).foregroundColor(.white)
            } else {
                Text(s.exName).font(.subheadline.weight(.semibold)).foregroundColor(.white).lineLimit(1)
                Text(s.setLine).font(.footnote).foregroundColor(muted).lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct LockCard: View {
    let s: WorkoutAttributes.ContentState

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text(s.title).font(.headline).foregroundColor(.white).lineLimit(1)
                Spacer(minLength: 8)
                Text(s.start, style: .timer)
                    .font(.subheadline.monospacedDigit()).foregroundColor(muted)
                    .multilineTextAlignment(.trailing).frame(maxWidth: 80, alignment: .trailing)
            }
            if let end = s.restEnd {
                HStack(alignment: .center, spacing: 8) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("Rest").font(.caption).foregroundColor(muted)
                        Text(timerInterval: min(Date(), end)...end, countsDown: true)
                            .font(.system(size: 34, weight: .bold).monospacedDigit()).foregroundColor(lime)
                    }
                    Spacer(minLength: 4)
                    if #available(iOS 17.0, *) {
                        CardButton("−15", "minus")
                        CardButton("+15", "plus")
                        CardButton("Skip", "skip", primary: true)
                    }
                }
                ProgressView(timerInterval: end.addingTimeInterval(-max(s.restTotal, 1))...end, countsDown: true,
                             label: { EmptyView() }, currentValueLabel: { EmptyView() })
                    .tint(lime)
            }
            HStack(alignment: .center, spacing: 8) {
                NextSet(s: s)
                if s.restEnd == nil && !s.exName.isEmpty {
                    if #available(iOS 17.0, *) { CardButton("Done", "done", primary: true) }
                }
            }
            Text("\(s.done) of \(s.total) sets done").font(.caption).foregroundColor(muted)
        }
        .padding(16)
    }
}

@available(iOS 17.0, *)
private struct CardButton: View {
    let label: String
    let action: String
    let primary: Bool
    init(_ label: String, _ action: String, primary: Bool = false) { self.label = label; self.action = action; self.primary = primary }

    var body: some View {
        Button(intent: CardActionIntent(action)) {
            Text(label).font(.subheadline.weight(.semibold))
                .foregroundColor(primary ? ink : .white)
                .padding(.horizontal, 12).padding(.vertical, 8)
                .background(primary ? lime : surface, in: RoundedRectangle(cornerRadius: 10))
        }
        .buttonStyle(.plain)
    }
}
