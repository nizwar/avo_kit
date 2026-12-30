/// The controllers Game Link can show a Mac: who the device says it is, its
/// HID report descriptor, and its input report.
///
/// The Xbox and PlayStation layouts are those controllers' own input reports.
/// Which of them macOS and games take for the real thing is known only on a
/// Mac whose app holds the entitlement (`VirtualController`).
public enum ControllerKind: UInt8, CaseIterable, Codable, Sendable {
    case xbox = 1
    case dualShock4 = 2
    case dualSense = 3
    /// A plain gamepad of no make: sixteen buttons, a hat, two sticks, two triggers.
    case generic = 4

    /// Whether it has motion sensors and a touchpad.
    public var isPlayStation: Bool { self == .dualShock4 || self == .dualSense }

    /// What a HID device says about itself.
    public struct Identity: Hashable, Sendable {
        public let vendorID: Int
        public let productID: Int
        public let manufacturer: String
        public let product: String
        public let transport: String
    }

    public var identity: Identity {
        switch self {
        case .xbox:
            Identity(vendorID: 0x045E, productID: 0x0B13, manufacturer: "Microsoft", product: "Xbox Wireless Controller",
                     transport: "Bluetooth Low Energy")
        case .dualShock4:
            Identity(vendorID: 0x054C, productID: 0x09CC, manufacturer: "Sony Interactive Entertainment", product: "Wireless Controller",
                     transport: "USB")
        case .dualSense:
            Identity(vendorID: 0x054C, productID: 0x0CE6, manufacturer: "Sony Interactive Entertainment",
                     product: "DualSense Wireless Controller", transport: "USB")
        case .generic:
            // 0x1209 / 0x0001: pid.codes' test identity, no maker's.
            Identity(vendorID: 0x1209, productID: 0x0001, manufacturer: "Avo", product: "Game Link Controller", transport: "Virtual")
        }
    }

    /// The input report's length, its report ID included.
    public var reportLength: Int {
        switch self {
        case .xbox: 17
        case .dualShock4, .dualSense: 64
        case .generic: 13
        }
    }

    // MARK: Report descriptors (USB HID 1.11 §6.2.2)

    public var reportDescriptor: [UInt8] {
        switch self {
        case .xbox: Self.xboxDescriptor
        case .dualShock4: Self.dualShock4Descriptor
        case .dualSense: Self.dualSenseDescriptor
        case .generic: Self.genericDescriptor
        }
    }

    private static let gamepad: [UInt8] = [0x05, 0x01, 0x09, 0x05, 0xA1, 0x01] // Generic Desktop, Game Pad, Application
    private static let end: [UInt8] = [0xC0]

    private static let xboxDescriptor: [UInt8] = gamepad + [
        0x85, 0x01,
        // Left stick X Y, right stick Z Rz: 16 bits each.
        0x09, 0x01, 0xA1, 0x00, 0x09, 0x30, 0x09, 0x31, 0x15, 0x00, 0x27, 0xFF, 0xFF, 0x00, 0x00, 0x95, 0x02, 0x75, 0x10, 0x81, 0x02, 0xC0,
        0x09, 0x01, 0xA1, 0x00, 0x09, 0x32, 0x09, 0x35, 0x15, 0x00, 0x27, 0xFF, 0xFF, 0x00, 0x00, 0x95, 0x02, 0x75, 0x10, 0x81, 0x02, 0xC0,
        // Left trigger (Brake) and right (Accelerator): 10 bits and 6 of padding.
        0x05, 0x02, 0x09, 0xC5, 0x15, 0x00, 0x26, 0xFF, 0x03, 0x95, 0x01, 0x75, 0x0A, 0x81, 0x02,
        0x15, 0x00, 0x25, 0x00, 0x75, 0x06, 0x95, 0x01, 0x81, 0x03,
        0x05, 0x02, 0x09, 0xC4, 0x15, 0x00, 0x26, 0xFF, 0x03, 0x95, 0x01, 0x75, 0x0A, 0x81, 0x02,
        0x15, 0x00, 0x25, 0x00, 0x75, 0x06, 0x95, 0x01, 0x81, 0x03,
        // Hat 1–8, 0 at rest, and 4 bits of padding.
        0x05, 0x01, 0x09, 0x39, 0x15, 0x01, 0x25, 0x08, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x66, 0x14, 0x00, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
        0x75, 0x04, 0x95, 0x01, 0x15, 0x00, 0x25, 0x00, 0x35, 0x00, 0x45, 0x00, 0x65, 0x00, 0x81, 0x03,
        // Fifteen buttons and a bit of padding.
        0x05, 0x09, 0x19, 0x01, 0x29, 0x0F, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x0F, 0x81, 0x02,
        0x15, 0x00, 0x25, 0x00, 0x75, 0x01, 0x95, 0x01, 0x81, 0x03,
        // Share (Consumer Record) and 7 bits of padding.
        0x05, 0x0C, 0x0A, 0xB2, 0x00, 0x15, 0x00, 0x25, 0x01, 0x95, 0x01, 0x75, 0x01, 0x81, 0x02,
        0x15, 0x00, 0x25, 0x00, 0x75, 0x07, 0x95, 0x01, 0x81, 0x03,
    ] + end

    private static let dualShock4Descriptor: [UInt8] = gamepad + [
        0x85, 0x01,
        // Sticks: 8 bits each.
        0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x04, 0x81, 0x02,
        // Hat 0–7, 8 at rest.
        0x09, 0x39, 0x15, 0x00, 0x25, 0x07, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x65, 0x14, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
        // Fourteen buttons and the report counter's 6 bits.
        0x65, 0x00, 0x05, 0x09, 0x19, 0x01, 0x29, 0x0E, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x0E, 0x81, 0x02,
        0x06, 0x00, 0xFF, 0x09, 0x20, 0x75, 0x06, 0x95, 0x01, 0x15, 0x00, 0x25, 0x7F, 0x81, 0x02,
        // Triggers.
        0x05, 0x01, 0x09, 0x33, 0x09, 0x34, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x02, 0x81, 0x02,
        // Battery, motion and touchpad: 54 vendor bytes.
        0x06, 0x00, 0xFF, 0x09, 0x21, 0x95, 0x36, 0x81, 0x02,
        // Feature reports: the sensors' calibration, the pairing address, the firmware's date and version.
        0x85, 0x02, 0x09, 0x24, 0x95, 0x24, 0xB1, 0x02,
        0x85, 0x12, 0x06, 0x02, 0xFF, 0x09, 0x21, 0x95, 0x0F, 0xB1, 0x02,
        0x85, 0xA3, 0x06, 0x80, 0xFF, 0x09, 0x44, 0x95, 0x30, 0xB1, 0x02,
    ] + end

    private static let dualSenseDescriptor: [UInt8] = gamepad + [
        0x85, 0x01,
        // Sticks and triggers: 8 bits each.
        0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, 0x09, 0x33, 0x09, 0x34,
        0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x06, 0x81, 0x02,
        // The report's sequence number.
        0x06, 0x00, 0xFF, 0x09, 0x20, 0x95, 0x01, 0x81, 0x02,
        // Hat 0–7, 8 at rest.
        0x05, 0x01, 0x09, 0x39, 0x15, 0x00, 0x25, 0x07, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x65, 0x14, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
        // Fifteen buttons and 13 vendor bits.
        0x65, 0x00, 0x05, 0x09, 0x19, 0x01, 0x29, 0x0F, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x0F, 0x81, 0x02,
        0x06, 0x00, 0xFF, 0x09, 0x21, 0x95, 0x0D, 0x81, 0x02,
        // Motion, touchpad and battery: 52 vendor bytes.
        0x06, 0x00, 0xFF, 0x09, 0x22, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x34, 0x81, 0x02,
        // Feature reports: the sensors' calibration, the pairing address, the firmware's date and version.
        0x85, 0x05, 0x09, 0x33, 0x95, 0x28, 0xB1, 0x02,
        0x85, 0x09, 0x09, 0x24, 0x95, 0x13, 0xB1, 0x02,
        0x85, 0x20, 0x09, 0x26, 0x95, 0x3F, 0xB1, 0x02,
    ] + end

    private static let genericDescriptor: [UInt8] = gamepad + [
        // Sixteen buttons.
        0x05, 0x09, 0x19, 0x01, 0x29, 0x10, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x10, 0x81, 0x02,
        // Hat 1–8, 0 at rest, and 4 bits of padding.
        0x05, 0x01, 0x09, 0x39, 0x15, 0x01, 0x25, 0x08, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x65, 0x14, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
        0x35, 0x00, 0x45, 0x00, 0x65, 0x00, 0x75, 0x04, 0x95, 0x01, 0x81, 0x03,
        // Sticks: signed 16 bits, down positive as HID has it.
        0x05, 0x01, 0x16, 0x01, 0x80, 0x26, 0xFF, 0x7F, 0x75, 0x10, 0x95, 0x04, 0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, 0x81, 0x02,
        // Triggers.
        0x05, 0x02, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x02, 0x09, 0xC5, 0x09, 0xC4, 0x81, 0x02,
    ] + end

    // MARK: Input reports

    /// The input report for `state`; `motion`, `touches` (two fingers) and `sequence` are the PlayStation controllers'.
    public func report(_ state: ControllerState, motion: ControllerMotion = .still, touches: [ControllerTouch] = [],
                       sequence: UInt8 = 0) -> [UInt8] {
        let buttons = state.buttons
        // A trigger pressed as a button is all the way down.
        let leftTrigger = buttons.contains(.leftTrigger) && state.leftTrigger == 0 ? 255 : state.leftTrigger
        let rightTrigger = buttons.contains(.rightTrigger) && state.rightTrigger == 0 ? 255 : state.rightTrigger
        let leftDown = buttons.contains(.leftTrigger) || leftTrigger >= Self.triggerPress
        let rightDown = buttons.contains(.rightTrigger) || rightTrigger >= Self.triggerPress
        var report = [UInt8]()
        report.reserveCapacity(reportLength)

        switch self {
        case .xbox:
            report.append(0x01)
            for axis in [Self.wide(state.leftX), Self.wide(state.leftY, inverted: true),
                         Self.wide(state.rightX), Self.wide(state.rightY, inverted: true)] { report.append(littleEndian: axis) }
            report.append(littleEndian: UInt16(Int(leftTrigger) * 1023 / 255))
            report.append(littleEndian: UInt16(Int(rightTrigger) * 1023 / 255))
            report.append(Self.hat(buttons).map { $0 + 1 } ?? 0)
            report.append(littleEndian: Self.bits(buttons, [(.a, 0), (.b, 1), (.x, 3), (.y, 4), (.leftShoulder, 6), (.rightShoulder, 7),
                                                           (.options, 10), (.menu, 11), (.home, 12), (.leftThumbstick, 13),
                                                           (.rightThumbstick, 14)]))
            report.append(0)

        case .dualShock4:
            report.append(0x01)
            report += Self.sticks(state)
            report += Self.playStationButtons(buttons, leftDown: leftDown, rightDown: rightDown)
            report.append((buttons.contains(.home) ? 1 : 0) | (buttons.contains(.touchpad) ? 2 : 0) | sequence << 2)
            report += [leftTrigger, rightTrigger]
            report += [UInt8](repeating: 0, count: reportLength - report.count)
            // The sensors' clock ticks every 16/3 µs.
            report.put(UInt16(truncatingIfNeeded: UInt64(motion.micros) * 3 / 16), at: 10)
            report.put(motion, at: 13)
            // Wired and charged.
            report[30] = 0x1B
            // One touch sample, of both fingers.
            report[33] = 1
            report[34] = sequence
            report.put(touches, at: 35, height: 942)

        case .dualSense:
            report.append(0x01)
            report += Self.sticks(state)
            report += [leftTrigger, rightTrigger, sequence]
            report += Self.playStationButtons(buttons, leftDown: leftDown, rightDown: rightDown)
            report.append((buttons.contains(.home) ? 1 : 0) | (buttons.contains(.touchpad) ? 2 : 0))
            report += [UInt8](repeating: 0, count: reportLength - report.count)
            report.put(motion, at: 16)
            // The sensors' clock ticks every 1/3 µs.
            let ticks = motion.micros &* 3
            report.put(UInt16(truncatingIfNeeded: ticks), at: 28)
            report.put(UInt16(truncatingIfNeeded: ticks >> 16), at: 30)
            report.put(touches, at: 33, height: 1080)
            // Charged.
            report[53] = 0x2A

        case .generic:
            var held = Self.bits(buttons, [(.a, 0), (.b, 1), (.x, 2), (.y, 3), (.leftShoulder, 4), (.rightShoulder, 5), (.options, 8),
                                           (.menu, 9), (.leftThumbstick, 10), (.rightThumbstick, 11), (.home, 12)])
            if leftDown { held |= 1 << 6 }
            if rightDown { held |= 1 << 7 }
            report.append(littleEndian: held)
            report.append(Self.hat(buttons).map { $0 + 1 } ?? 0)
            for axis in [state.leftX, Self.negated(state.leftY), state.rightX, Self.negated(state.rightY)] {
                report.append(littleEndian: UInt16(bitPattern: axis))
            }
            report += [leftTrigger, rightTrigger]
        }
        return report
    }

    /// The feature report `id`, its ID included; nil for one this controller doesn't have.
    ///
    /// The calibration is nominal: no bias, 16 a degree a second, 8192 a g, which is what `ControllerMotion` carries.
    public func featureReport(_ id: UInt8) -> [UInt8]? {
        var report: [UInt8]
        switch (self, id) {
        case (.dualShock4, 0x02): report = [UInt8](repeating: 0, count: 37)
        case (.dualSense, 0x05): report = [UInt8](repeating: 0, count: 41)
        case (.dualShock4, 0x12): report = [UInt8](repeating: 0, count: 16)
        case (.dualSense, 0x09): report = [UInt8](repeating: 0, count: 20)
        case (.dualShock4, 0xA3): report = [UInt8](repeating: 0, count: 49)
        case (.dualSense, 0x20): report = [UInt8](repeating: 0, count: 64)
        default: return nil
        }
        report[0] = id
        if id == 0x02 || id == 0x05 {
            // Three biases of 0; each axis' reading at +540 and −540 °/s; those speeds; each axis' reading at +1 and −1 g.
            for axis in 0..<3 {
                report.put(UInt16(bitPattern: 8640), at: 7 + 4 * axis)
                report.put(UInt16(bitPattern: -8640), at: 9 + 4 * axis)
                report.put(UInt16(bitPattern: 8192), at: 23 + 4 * axis)
                report.put(UInt16(bitPattern: -8192), at: 25 + 4 * axis)
            }
            report.put(540, at: 19)
            report.put(540, at: 21)
        } else if id == 0x12 || id == 0x09 {
            // A locally administered address.
            report.replaceSubrange(1...6, with: [0x01, 0x00, 0x6B, 0x6E, 0x6C, 0x02])
        }
        return report
    }

    /// How far a trigger goes before its button counts as pressed too.
    private static let triggerPress: UInt8 = 30

    /// 0 up, clockwise to 7 up-left; nil at rest. Opposite directions held together cancel out.
    static func hat(_ buttons: ControllerButtons) -> UInt8? {
        let x = (buttons.contains(.right) ? 1 : 0) - (buttons.contains(.left) ? 1 : 0)
        let y = (buttons.contains(.up) ? 1 : 0) - (buttons.contains(.down) ? 1 : 0)
        return switch (x, y) {
        case (0, 1): 0
        case (1, 1): 1
        case (1, 0): 2
        case (1, -1): 3
        case (0, -1): 4
        case (-1, -1): 5
        case (-1, 0): 6
        case (-1, 1): 7
        default: nil
        }
    }

    private static func bits(_ buttons: ControllerButtons, _ places: [(ControllerButtons, Int)]) -> UInt16 {
        places.reduce(0) { buttons.contains($1.0) ? $0 | 1 << $1.1 : $0 }
    }

    private static func negated(_ value: Int16) -> Int16 { value == .min ? .max : -value }

    /// A stick's axis as 0…65535, 32768 at rest.
    private static func wide(_ value: Int16, inverted: Bool = false) -> UInt16 {
        UInt16(Int(inverted ? negated(value) : value) + 32768)
    }

    /// The four stick axes as 0…255, 128 at rest, down positive.
    private static func sticks(_ state: ControllerState) -> [UInt8] {
        [wide(state.leftX), wide(state.leftY, inverted: true), wide(state.rightX), wide(state.rightY, inverted: true)].map { UInt8($0 >> 8) }
    }

    /// The hat with the face buttons, then the shoulders, triggers, Share, Options and stick presses.
    private static func playStationButtons(_ buttons: ControllerButtons, leftDown: Bool, rightDown: Bool) -> [UInt8] {
        var first = hat(buttons) ?? 8
        if buttons.contains(.x) { first |= 1 << 4 }
        if buttons.contains(.a) { first |= 1 << 5 }
        if buttons.contains(.b) { first |= 1 << 6 }
        if buttons.contains(.y) { first |= 1 << 7 }
        var second = UInt8(bits(buttons, [(.leftShoulder, 0), (.rightShoulder, 1), (.options, 4), (.menu, 5), (.leftThumbstick, 6),
                                          (.rightThumbstick, 7)]))
        if leftDown { second |= 1 << 2 }
        if rightDown { second |= 1 << 3 }
        return [first, second]
    }
}

private extension [UInt8] {
    mutating func append(littleEndian value: UInt16) {
        append(UInt8(truncatingIfNeeded: value))
        append(UInt8(truncatingIfNeeded: value >> 8))
    }

    mutating func put(_ value: UInt16, at index: Int) {
        self[index] = UInt8(truncatingIfNeeded: value)
        self[index + 1] = UInt8(truncatingIfNeeded: value >> 8)
    }

    /// Gyro x y z, then the accelerometer's.
    mutating func put(_ motion: ControllerMotion, at index: Int) {
        for axis in 0..<3 {
            put(UInt16(bitPattern: motion.gyro[axis]), at: index + 2 * axis)
            put(UInt16(bitPattern: motion.accel[axis]), at: index + 6 + 2 * axis)
        }
    }

    /// Two fingers, four bytes each: the touch's number (its top bit set while it is up), then x and y in 12 bits.
    mutating func put(_ touches: [ControllerTouch], at index: Int, height: Int) {
        for finger in 0..<2 {
            let touch = finger < touches.count ? touches[finger] : ControllerTouch()
            let x = Int(touch.x) * 1919 / 65535, y = Int(touch.y) * (height - 1) / 65535
            let at = index + 4 * finger
            self[at] = touch.id & 0x7F | (touch.down ? 0 : 0x80)
            self[at + 1] = UInt8(x & 0xFF)
            self[at + 2] = UInt8(x >> 8 | (y & 0x0F) << 4)
            self[at + 3] = UInt8(y >> 4)
        }
    }
}
