/// Buttons held on a controller, by the bits a GAMEPAD record carries (the
/// order of AvoKeymap's `GamepadButton`, Home after its sixteen).
public struct ControllerButtons: OptionSet, Hashable, Sendable {
    public let rawValue: UInt32
    public init(rawValue: UInt32) { self.rawValue = rawValue }

    /// The bottom, right, left and top face buttons (PlayStation: cross, circle, square, triangle).
    public static let a = ControllerButtons(rawValue: 1 << 0)
    public static let b = ControllerButtons(rawValue: 1 << 1)
    public static let x = ControllerButtons(rawValue: 1 << 2)
    public static let y = ControllerButtons(rawValue: 1 << 3)
    public static let leftShoulder = ControllerButtons(rawValue: 1 << 4)
    public static let rightShoulder = ControllerButtons(rawValue: 1 << 5)
    public static let leftTrigger = ControllerButtons(rawValue: 1 << 6)
    public static let rightTrigger = ControllerButtons(rawValue: 1 << 7)
    public static let up = ControllerButtons(rawValue: 1 << 8)
    public static let down = ControllerButtons(rawValue: 1 << 9)
    public static let left = ControllerButtons(rawValue: 1 << 10)
    public static let right = ControllerButtons(rawValue: 1 << 11)
    public static let leftThumbstick = ControllerButtons(rawValue: 1 << 12)
    public static let rightThumbstick = ControllerButtons(rawValue: 1 << 13)
    /// Start: Xbox's menu button, PlayStation's Options.
    public static let menu = ControllerButtons(rawValue: 1 << 14)
    /// Select: Xbox's view button, PlayStation's Share or Create.
    public static let options = ControllerButtons(rawValue: 1 << 15)
    public static let home = ControllerButtons(rawValue: 1 << 16)
    /// PlayStation's touchpad pressed in.
    public static let touchpad = ControllerButtons(rawValue: 1 << 17)
}

/// Everything on a controller at one moment: sticks −32767…32767 with up
/// positive, triggers 0–255.
public struct ControllerState: Hashable, Sendable {
    public var buttons: ControllerButtons
    public var leftX: Int16
    public var leftY: Int16
    public var rightX: Int16
    public var rightY: Int16
    public var leftTrigger: UInt8
    public var rightTrigger: UInt8

    public init(buttons: ControllerButtons = [], leftX: Int16 = 0, leftY: Int16 = 0, rightX: Int16 = 0, rightY: Int16 = 0,
                leftTrigger: UInt8 = 0, rightTrigger: UInt8 = 0) {
        self.buttons = buttons
        self.leftX = leftX
        self.leftY = leftY
        self.rightX = rightX
        self.rightY = rightY
        self.leftTrigger = leftTrigger
        self.rightTrigger = rightTrigger
    }

    /// Nothing held, the sticks at rest.
    public static let neutral = ControllerState()
}

/// A controller's motion sensors at one moment: gyro in degrees a second × 16,
/// accelerometer in g × 8192; x right, y out of the controller's face, z
/// toward the player. `micros` is the sensor's clock and wraps.
public struct ControllerMotion: Hashable, Sendable {
    public var gyro: SIMD3<Int16>
    public var accel: SIMD3<Int16>
    public var micros: UInt32

    public init(gyro: SIMD3<Int16> = .zero, accel: SIMD3<Int16> = SIMD3(0, 8192, 0), micros: UInt32 = 0) {
        self.gyro = gyro
        self.accel = accel
        self.micros = micros
    }

    /// Lying still, face up.
    public static let still = ControllerMotion()
}

/// A finger on a PlayStation controller's touchpad: `x`, `y` 0–65535 across it.
public struct ControllerTouch: Hashable, Sendable {
    public var down: Bool
    public var x: UInt16
    public var y: UInt16
    /// Another number for each new touch (7 bits).
    public var id: UInt8

    public init(down: Bool = false, x: UInt16 = 0, y: UInt16 = 0, id: UInt8 = 0) {
        self.down = down
        self.x = x
        self.y = y
        self.id = id
    }
}
