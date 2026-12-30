#if os(macOS)
import Foundation
import IOKit
import IOKit.hidsystem
import Security

/// A controller a Mac shows its games; tests hand in their own.
public protocol ControllerDevice: AnyObject, Sendable {
    func send(_ state: ControllerState)
    /// Its motion sensors read this now (PlayStation; nothing on the others).
    func send(_ motion: ControllerMotion)
    /// The fingers on its touchpad now, at most two (PlayStation; nothing on the others).
    func send(_ touches: [ControllerTouch])
    /// Unplugs it; it takes nothing more.
    func remove()
}

/// A HID device of this process (`IOHIDUserDevice`) that macOS lists as a
/// controller of its `kind`. No kernel extension and no driver.
///
/// Apple gates it: the app needs `com.apple.developer.hid.virtual.device`,
/// which it grants to a developer account on request. Without it macOS makes
/// no device, and an app signed with it but not granted it doesn't start, so
/// `isAvailable` reads what this process really holds.
public final class VirtualController: ControllerDevice, @unchecked Sendable {
    public static let entitlement = "com.apple.developer.hid.virtual.device"

    /// Whether this process may make controllers.
    public static var isAvailable: Bool {
        guard let task = SecTaskCreateFromSelf(nil) else { return false }
        return SecTaskCopyValueForEntitlement(task, entitlement as CFString, nil) as? Bool == true
    }

    public let kind: ControllerKind
    private let device: IOHIDUserDevice
    private let queue = DispatchQueue(label: "com.avodroid.gamelink.controller")
    private let lock = NSLock()
    private var last: [UInt8]
    private var state = ControllerState.neutral
    private var motion = ControllerMotion.still
    private var touches = [ControllerTouch(), ControllerTouch()]
    private var touchCount: UInt8 = 0
    private var sequence: UInt8 = 0
    private var removed = false

    /// Plugs a controller in; nil when macOS makes none (no entitlement).
    public init?(kind: ControllerKind) {
        let identity = kind.identity
        let properties: [String: Any] = [
            kIOHIDReportDescriptorKey: Data(kind.reportDescriptor),
            kIOHIDVendorIDKey: identity.vendorID,
            kIOHIDProductIDKey: identity.productID,
            kIOHIDManufacturerKey: identity.manufacturer,
            kIOHIDProductKey: identity.product,
            kIOHIDTransportKey: identity.transport,
            kIOHIDSerialNumberKey: "avo-game-link",
            kIOHIDPrimaryUsagePageKey: kHIDPage_GenericDesktop,
            kIOHIDPrimaryUsageKey: kHIDUsage_GD_GamePad,
            kIOHIDMaxInputReportSizeKey: kind.reportLength,
        ]
        guard let device = IOHIDUserDeviceCreateWithProperties(kCFAllocatorDefault, properties as CFDictionary, 0) else { return nil }
        self.kind = kind
        self.device = device
        last = kind.report(.neutral)
        IOHIDUserDeviceSetDispatchQueue(device, queue)
        // Released only once cancelled, as IOHIDUserDevice asks.
        let alive = Unmanaged.passRetained(device)
        IOHIDUserDeviceSetCancelHandler(device) { alive.release() }
        IOHIDUserDeviceRegisterGetReportBlock(device) { [weak self] type, id, buffer, length in
            guard let self else { return kIOReturnUnsupported }
            let report: [UInt8]
            switch type {
            case kIOHIDReportTypeInput: report = lock.withLock { last }
            case kIOHIDReportTypeFeature:
                guard let feature = kind.featureReport(UInt8(truncatingIfNeeded: id)) else { return kIOReturnUnsupported }
                report = feature
            default: return kIOReturnUnsupported
            }
            let count = min(length.pointee, report.count)
            for index in 0..<count { buffer[index] = report[index] }
            length.pointee = count
            return kIOReturnSuccess
        }
        IOHIDUserDeviceActivate(device)
        send(.neutral)
    }

    deinit { remove() }

    public func send(_ state: ControllerState) {
        lock.withLock {
            self.state = state
            post()
        }
    }

    public func send(_ motion: ControllerMotion) {
        guard kind.isPlayStation else { return }
        lock.withLock {
            self.motion = motion
            post()
        }
    }

    public func send(_ touches: [ControllerTouch]) {
        guard kind.isPlayStation else { return }
        lock.withLock {
            for finger in 0..<2 {
                var now = finger < touches.count ? touches[finger] : ControllerTouch()
                let before = self.touches[finger]
                if now.down, !before.down {
                    touchCount = (touchCount + 1) & 0x7F
                    now.id = touchCount
                } else {
                    now.id = before.id
                }
                if !now.down { (now.x, now.y) = (before.x, before.y) }
                self.touches[finger] = now
            }
            post()
        }
    }

    /// Everything as it is now, as one report (under the lock).
    private func post() {
        guard !removed else { return }
        sequence &+= 1
        let report = kind.report(state, motion: motion, touches: touches, sequence: sequence)
        last = report
        _ = IOHIDUserDeviceHandleReportWithTimeStamp(device, mach_absolute_time(), report, report.count)
    }

    public func remove() {
        lock.withLock {
            guard !removed else { return }
            removed = true
            IOHIDUserDeviceCancel(device)
        }
    }
}
#endif
