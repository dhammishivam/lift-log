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

    // iOS caps the lock-screen card at about 160 pt tall, so everything here is kept tight:
    // header with sets done and workout time, the rest row, a thin progress bar, then the next set.
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(s.title).font(.subheadline.weight(.semibold)).foregroundColor(.white).lineLimit(1)
                Spacer(minLength: 6)
                Text("\(s.done)/\(s.total) sets ·").font(.caption.monospacedDigit()).foregroundColor(muted).lineLimit(1)
                Text(s.start, style: .timer)
                    .font(.caption.monospacedDigit()).foregroundColor(muted)
                    .multilineTextAlignment(.trailing).frame(width: 44, alignment: .trailing)
            }
            if let end = s.restEnd {
                HStack(alignment: .center, spacing: 6) {
                    Text(timerInterval: min(Date(), end)...end, countsDown: true)
                        .font(.system(size: 30, weight: .bold).monospacedDigit()).foregroundColor(lime)
                        .lineLimit(1).minimumScaleFactor(0.7)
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
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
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
                .padding(.horizontal, 11).padding(.vertical, 7)
                .background(primary ? lime : surface, in: RoundedRectangle(cornerRadius: 10))
        }
        .buttonStyle(.plain)
    }
}
